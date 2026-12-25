"""Strict structural/track probe for PES2018 Xbox 360 Fox Engine .gani files.

Header/node/track metadata are big-endian in the verified X360 samples. Channel
payloads retain LSB-first packed bits and little-endian scalar/half-float values.
The output is diagnostic: no bone names or face-rig binding are inferred.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
from collections import Counter
from pathlib import Path
from typing import Any

MAGIC = 0x0BFCA2D2
TYPE_NAMES = {
    0: "QUAT",
    1: "FLOAT",
    2: "VECTOR2",
    3: "VECTOR3",
    4: "VECTOR4",
    5: "QUAT_DIFF",
    6: "VECTOR_DIFF",
}
VECTOR_COMPONENTS = {1: 1, 2: 2, 3: 3, 4: 4, 6: 3}
MAX_GROUPS = 4096
MAX_CHANNELS = 16384
MAX_FRAMES = 1_000_000


class GaniProbeError(ValueError):
    """Invalid or unsupported GANI source structure."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


class BitReader:
    def __init__(self, data: bytes):
        self.data = data
        self.bit = 0

    @property
    def remaining(self) -> int:
        return len(self.data) * 8 - self.bit

    def read(self, count: int) -> int:
        if count < 0 or self.bit + count > len(self.data) * 8:
            raise GaniProbeError("packed channel read exceeds its bounded data segment")
        value = 0
        for index in range(count):
            value |= ((self.data[self.bit >> 3] >> (self.bit & 7)) & 1) << index
            self.bit += 1
        return value


def _read_packed_quaternion(reader: BitReader, bit_size: int) -> dict[str, Any]:
    maximum = (1 << bit_size) - 1
    theta = reader.read(bit_size)
    x_share = reader.read(bit_size)
    y_share = reader.read(bit_size)
    signs = [reader.read(1) for _ in range(3)]
    fractions = [theta / maximum, x_share / maximum, y_share / maximum]
    z_share = 1.0 - fractions[1] - fractions[2]
    axis_length = math.sqrt(fractions[1] ** 2 + fractions[2] ** 2 + z_share ** 2)
    half_angle = fractions[0] * math.pi / 2.0
    scale = math.sin(half_angle) / axis_length if axis_length > 1e-9 else 0.0
    quaternion = [
        (-1.0 if signs[0] else 1.0) * fractions[1] * scale,
        (-1.0 if signs[1] else 1.0) * fractions[2] * scale,
        (-1.0 if signs[2] else 1.0) * z_share * scale,
        math.cos(half_angle),
    ]
    return {
        "packed_fractions": fractions,
        "axis_sign_bits": signs,
        "quaternion_candidate_xyzw": quaternion,
    }


def _read_half_or_float(data: bytes, offset: int, width: int) -> float:
    if width == 2:
        value = struct.unpack_from("<e", data, offset)[0]
    elif width == 4:
        value = struct.unpack_from("<f", data, offset)[0]
    else:
        raise GaniProbeError(f"unsupported vector scalar width: {width}")
    if not math.isfinite(value):
        raise GaniProbeError("non-finite scalar in animation channel")
    return float(value)


def _decode_channel(data: bytes, channel: dict[str, Any], frames: int) -> dict[str, Any]:
    kind = channel["type"]
    size = channel["value_size"]
    if kind in (0, 5):
        if size not in (12, 20):
            raise GaniProbeError(f"unsupported packed quaternion bit size: {size}")
        reader = BitReader(data)
        key_bits = 3 * size + 3
        if reader.remaining < key_bits:
            raise GaniProbeError("channel does not contain one complete packed quaternion key")
        keys = []
        frame = 0
        keys.append({"frame": frame, **_read_packed_quaternion(reader, size)})
        while frame < frames and reader.remaining >= 8:
            step = reader.read(8)
            if step == 0:
                break
            if reader.remaining < key_bits:
                break
            frame += step
            keys.append({"frame": frame, **_read_packed_quaternion(reader, size)})
        return {"key_count": len(keys), "keys": keys}

    components = VECTOR_COMPONENTS.get(kind)
    if components is None:
        raise GaniProbeError(f"unsupported channel type: {kind}")
    if size not in (16, 32):
        raise GaniProbeError(f"unsupported vector scalar bit size: {size}")
    width = size // 8
    value_bytes = components * width
    if len(data) < value_bytes:
        raise GaniProbeError("channel does not contain one complete vector/scalar key")

    def read_value(pos: int) -> list[float]:
        return [_read_half_or_float(data, pos + i * width, width) for i in range(components)]

    keys = [{"frame": 0, "value": read_value(0)}]
    pos = value_bytes
    frame = 0
    while frame < frames and pos < len(data):
        step = data[pos]
        pos += 1
        if step == 0 or pos + value_bytes > len(data):
            break
        frame += step
        keys.append({"frame": frame, "value": read_value(pos)})
        pos += value_bytes
    return {"key_count": len(keys), "keys": keys}


def parse_gani(data: bytes, source_name: str = "<memory>") -> dict[str, Any]:
    if len(data) < 0xA4:
        raise GaniProbeError("GANI file is shorter than the fixed motion header")
    magic, node_offset, declared_size = struct.unpack_from(">III", data, 0)
    if magic != MAGIC:
        raise GaniProbeError(f"unexpected X360 GANI magic: 0x{magic:08x}")
    if declared_size != len(data):
        raise GaniProbeError(
            f"declared GANI size {declared_size} does not match file size {len(data)}"
        )
    if node_offset < 0x20 or node_offset + 0x70 + 20 > declared_size:
        raise GaniProbeError("GANI node offset is outside the file")
    motion_marker_offset = node_offset + 0x30
    if data[motion_marker_offset:motion_marker_offset + 6] != b"MOTION":
        raise GaniProbeError("GANI motion node marker is missing")
    motion_offset = node_offset + 0x70
    group_count = struct.unpack_from(">I", data, motion_offset)[0]
    frame_count = struct.unpack_from(">I", data, motion_offset + 12)[0]
    ticks_per_frame = struct.unpack_from(">b", data, motion_offset + 16)[0]
    if not 0 < group_count <= MAX_GROUPS:
        raise GaniProbeError(f"invalid GANI track-group count: {group_count}")
    if not 0 < frame_count <= MAX_FRAMES:
        raise GaniProbeError(f"invalid GANI frame count: {frame_count}")
    if ticks_per_frame <= 0:
        raise GaniProbeError(f"invalid GANI ticks-per-frame value: {ticks_per_frame}")
    table_start = motion_offset + 20
    table_end = table_start + group_count * 4
    if table_end > declared_size:
        raise GaniProbeError("GANI track-group offset table exceeds the file")
    group_offsets = struct.unpack_from(f">{group_count}I", data, table_start)

    channels: list[dict[str, Any]] = []
    group_rows = []
    for group_index, relative_offset in enumerate(group_offsets):
        group_pos = motion_offset + relative_offset
        if relative_offset < 20 + group_count * 4 or group_pos + 8 > declared_size:
            raise GaniProbeError(f"track group {group_index} has an invalid offset")
        track_hash = struct.unpack_from(">I", data, group_pos)[0]
        segment_count = data[group_pos + 4]
        descriptor_start = group_pos + 8
        descriptor_end = descriptor_start + segment_count * 8
        if segment_count > 64 or descriptor_end > declared_size:
            raise GaniProbeError(f"track group {group_index} has invalid segment descriptors")
        group_rows.append({
            "group_index": group_index,
            "track_hash_hex": f"0x{track_hash:08x}",
            "segment_count": segment_count,
        })
        for segment_index in range(segment_count):
            descriptor_pos = descriptor_start + segment_index * 8
            relative_data_offset, channel_index = struct.unpack_from(">Ih", data, descriptor_pos)
            type_flags = data[descriptor_pos + 6]
            value_size = data[descriptor_pos + 7]
            channel_type = type_flags & 0x0F
            if channel_type not in TYPE_NAMES:
                raise GaniProbeError(
                    f"channel {channel_index} uses unknown type nibble {channel_type}"
                )
            data_start = descriptor_pos + relative_data_offset
            if relative_data_offset < 8 or data_start < descriptor_end or data_start >= declared_size:
                raise GaniProbeError(f"channel {channel_index} has an invalid data offset")
            channels.append({
                "group_index": group_index,
                "track_hash_hex": f"0x{track_hash:08x}",
                "channel_index": channel_index,
                "type": channel_type,
                "type_name": TYPE_NAMES[channel_type],
                "type_flags": type_flags,
                "flags_high_nibble": type_flags >> 4,
                "value_size": value_size,
                "descriptor_offset": descriptor_pos,
                "data_start": data_start,
            })
            if len(channels) > MAX_CHANNELS:
                raise GaniProbeError("GANI exceeds maximum supported channel count")

    if not channels:
        raise GaniProbeError("GANI contains no channel descriptors")
    channel_indices = [row["channel_index"] for row in channels]
    if any(index < 0 for index in channel_indices):
        raise GaniProbeError("GANI contains a negative channel index")
    if len(set(channel_indices)) != len(channel_indices):
        raise GaniProbeError("GANI contains duplicate channel indices")
    ordered = sorted(channels, key=lambda row: row["data_start"])
    for index, row in enumerate(ordered):
        end = ordered[index + 1]["data_start"] if index + 1 < len(ordered) else declared_size
        if end <= row["data_start"]:
            raise GaniProbeError("GANI channels overlap or have an empty data range")
        row["data_end"] = end
        row["data_size"] = end - row["data_start"]

    key_counts = []
    for row in channels:
        payload = data[row["data_start"]:row["data_end"]]
        decoded = _decode_channel(payload, row, frame_count)
        row["key_count"] = decoded["key_count"]
        row["keys"] = decoded["keys"]
        row["data_sha256"] = sha256(payload)
        row["last_key_frame"] = decoded["keys"][-1]["frame"] if decoded["keys"] else None
        row["last_key_exceeds_declared_frames"] = bool(
            decoded["keys"] and decoded["keys"][-1]["frame"] > frame_count
        )
        key_counts.append(decoded["key_count"])

    channels.sort(key=lambda row: row["channel_index"])
    type_counts = Counter(row["type_name"] for row in channels)
    fps = 300.0 / ticks_per_frame
    lower_name = source_name.casefold()
    is_demo = "audi_yell" in lower_name or "fixdemo" in lower_name or "demo" in lower_name
    return {
        "format": "keeyx-pes18-x360-gani-probe-v1",
        "source": {
            "name": source_name,
            "size_bytes": len(data),
            "sha256": sha256(data),
            "magic_be_hex": f"0x{magic:08x}",
            "declared_size_matches_file": True,
            "metadata_byte_order": "big_endian",
            "channel_payload_encoding": "LSB_first_packed_bits_and_little_endian_half_or_float_values",
        },
        "motion": {
            "node_offset": node_offset,
            "motion_header_offset": motion_offset,
            "track_group_count": group_count,
            "channel_count": len(channels),
            "frame_count": frame_count,
            "ticks_per_frame": ticks_per_frame,
            "fps_candidate": fps,
            "duration_seconds_candidate": frame_count / fps,
        },
        "groups": group_rows,
        "summary": {
            "channel_type_counts": dict(sorted(type_counts.items())),
            "total_decoded_keys": sum(key_counts),
            "channels_with_keys": sum(count > 0 for count in key_counts),
            "channels_last_key_beyond_declared_frames": sum(
                row["last_key_exceeds_declared_frames"] for row in channels
            ),
            "track_names_resolved": False,
            "bone_names_mapped": False,
            "face_rig_mapped": False,
            "real_face_pose_validated": False,
        },
        "scope": {
            "asset_family": "demo_animation_candidate" if is_demo else "unclassified_gani_payload",
            "player_face_animation": False if is_demo else None,
            "note": (
                "The supplied source paths identify demo Audi yell clips; this validates an X360 GANI layout, "
                "not a player-face clip or face-rig mapping."
                if is_demo else
                "GANI channel structure parsed; animation family and rig binding remain unclassified."
            ),
        },
        "channels": channels,
        "limitations": [
            "Track hashes and channel indices are preserved; no bone names are inferred without the matching FRIG/ASK rig data.",
            "Quaternion candidates use a published PES-family decode formula; the rotation convention is not validated against an X360 face rig.",
            "No retargeting, face deformation, GLB, or runtime asset is produced by this probe.",
        ],
    }


def build_report(
    paths: list[Path], output_path: Path, provenance_report_path: Path | None = None
) -> dict[str, Any]:
    if not paths:
        raise GaniProbeError("at least one .gani file is required")
    provenance: dict[str, dict[str, Any]] = {}
    source_asset = None
    if provenance_report_path is not None:
        raw = json.loads(provenance_report_path.read_text(encoding="utf-8"))
        source_asset = {
            "release_tag": raw.get("release_tag"),
            "release_asset_size": raw.get("release_asset_size"),
            "release_asset_digest": raw.get("release_asset_digest"),
            "release_asset_provenance": raw.get("release_asset_provenance"),
        }
        for member in raw.get("selected_stfs_members", []):
            for item in member.get("selected_payloads", []):
                if item.get("output_file"):
                    provenance[str(item["output_file"])] = {
                        "zip_member": item.get("zip_member", member.get("zip_member")),
                        "inner_cpk_name": member.get("inner_cpk_name"),
                        "inner_cpk_sha256": member.get("inner_cpk_sha256"),
                        "cpk_entry": item.get("cpk_entry"),
                        "role": item.get("role"),
                        "stored_size": item.get("stored_size"),
                        "extract_size": item.get("extract_size"),
                        "stored_sha256": item.get("stored_sha256"),
                        "payload_sha256": item.get("payload_sha256"),
                    }
    results = []
    for path in paths:
        if not path.is_file():
            raise FileNotFoundError(path)
        try:
            payload = path.read_bytes()
            result = parse_gani(payload, path.as_posix())
            result["status"] = "decoded_for_structural_track_probe"
            source_row = provenance.get(path.name)
            if source_row is not None:
                payload_hash = result["source"]["sha256"]
                result["source_provenance"] = {
                    **source_row,
                    "payload_hash_matches_prior_extraction_report": (
                        payload_hash == source_row.get("payload_sha256")
                    ),
                }
            else:
                result["source_provenance"] = None
        except (OSError, ValueError, struct.error) as exc:
            result = {
                "source": {"name": path.as_posix()},
                "status": "rejected",
                "error": str(exc)[:500],
                "source_provenance": provenance.get(path.name),
            }
        results.append(result)
    accepted = [row for row in results if row.get("status") == "decoded_for_structural_track_probe"]
    provenance_crosschecked = (
        provenance_report_path is not None
        and len(accepted) == len(results)
        and all(
            isinstance(row.get("source_provenance"), dict)
            and row["source_provenance"].get("payload_hash_matches_prior_extraction_report") is True
            for row in accepted
        )
    )
    provenance_required_but_failed = provenance_report_path is not None and not provenance_crosschecked
    report = {
        "format": "keeyx-pes18-x360-gani-batch-probe-v1",
        "status": "complete" if len(accepted) == len(results) and not provenance_required_but_failed else "partial",
        "source_file_count": len(results),
        "source_asset": source_asset,
        "provenance_report": (
            provenance_report_path.as_posix() if provenance_report_path is not None else None
        ),
        "decoded_file_count": len(accepted),
        "rejected_file_count": len(results) - len(accepted),
        "results": results,
        "evidence_gate": {
            "x360_gani_container_parsed": bool(accepted),
            "x360_gani_payloads_track_descriptors_decoded": bool(accepted),
            "x360_demo_gani_source_hashes_crosschecked": provenance_crosschecked,
            "face_animation_clip_verified": False,
            "face_ask_or_frig_decoded": False,
            "tracks_mapped_to_40_bone_face_rig": False,
            "real_face_pose_validated": False,
            "production_glb_approved": False,
        },
        "interpretation_limit": (
            "A correctly parsed X360 demo GANI validates only the container/track descriptor/packed channel layer. "
            "It does not establish that the clip is a player-face animation or that its channel indices map to the FACE rig."
        ),
    }
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", nargs="+", type=Path, help="extracted X360 .gani files")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--provenance-report", type=Path)
    args = parser.parse_args()
    report = build_report(args.files, args.output, args.provenance_report)
    print(json.dumps({
        "status": report["status"],
        "source_file_count": report["source_file_count"],
        "decoded_file_count": report["decoded_file_count"],
        "rejected_file_count": report["rejected_file_count"],
        "face_animation_clip_verified": report["evidence_gate"]["face_animation_clip_verified"],
        "x360_demo_gani_source_hashes_crosschecked": report["evidence_gate"]["x360_demo_gani_source_hashes_crosschecked"],
    }, indent=2))
    return 0 if report["status"] == "complete" else 2


if __name__ == "__main__":
    raise SystemExit(main())
