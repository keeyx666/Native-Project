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
CANDIDATE_TICKS_PER_FRAME = 96  # PHASE399-observed tick/frame candidate; not engine timing proof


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


def _read_half_or_float(data: bytes, offset: int, width: int) -> dict[str, Any]:
    if width not in (2, 4):
        raise GaniProbeError(f"unsupported vector scalar width: {width}")
    raw = data[offset:offset + width]
    if len(raw) != width:
        raise GaniProbeError("scalar read exceeds its bounded channel payload")
    raw_bits = int.from_bytes(raw, "little", signed=False)
    if width == 2:
        value = struct.unpack("<e", raw)[0]
        if not math.isfinite(value):
            # Preserve the exact non-finite IEEE-754 half-float source marker.
            # The batch validator independently checks status, raw bytes,
            # little-endian bits and source offset before accepting JSON null.
            return {
                "value": None,
                "status": "non_finite_preserved",
                "raw_hex": raw.hex(),
                "raw_bits_hex": f"0x{raw_bits:04X}",
            }
    else:
        value = struct.unpack("<f", raw)[0]
        if not math.isfinite(value):
            raise GaniProbeError(
                f"non-finite float32 scalar with raw bits 0x{raw_bits:08X}"
            )
    return {
        "value": float(value),
        "status": "finite",
        "raw_hex": raw.hex(),
        "raw_bits_hex": f"0x{raw_bits:0{width * 2}X}",
    }


def _decode_channel(data: bytes, channel: dict[str, Any], frames: int,
                    source_offset: int = 0) -> dict[str, Any]:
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
        terminal_form = "static_single_key"
        while frame < frames * CANDIDATE_TICKS_PER_FRAME:
            # A delta byte is meaningful only when a complete following packed
            # quaternion could fit. Otherwise these are trailing alignment/
            # padding bits, not an observed zero-delta terminator.
            if reader.remaining < 8 + key_bits:
                terminal_form = "static_single_key" if len(keys) == 1 else "payload_boundary"
                break
            step = reader.read(8)
            if step == 0:
                terminal_form = "zero_delta_terminal"
                break
            frame += step
            keys.append({"frame": frame, **_read_packed_quaternion(reader, size)})
            terminal_form = "payload_boundary"
        return {"key_count": len(keys), "keys": keys, "terminal_form": terminal_form}

    components = VECTOR_COMPONENTS.get(kind)
    if components is None:
        raise GaniProbeError(f"unsupported channel type: {kind}")
    if size not in (16, 32):
        raise GaniProbeError(f"unsupported vector scalar bit size: {size}")
    width = size // 8
    value_bytes = components * width
    if len(data) < value_bytes:
        raise GaniProbeError("channel does not contain one complete vector/scalar key")

    def read_value(pos: int) -> dict[str, Any]:
        decoded = [_read_half_or_float(data, pos + i * width, width) for i in range(components)]
        return {
            "value": [item["value"] for item in decoded],
            "component_status": [item["status"] for item in decoded],
            "component_raw_hex": [item["raw_hex"] for item in decoded],
            "component_raw_bits_hex": [item["raw_bits_hex"] for item in decoded],
            "component_data_offsets": [source_offset + pos + i * width for i in range(components)],
        }

    keys = [{"frame": 0, **read_value(0)}]
    pos = value_bytes
    frame = 0
    terminal_form = "static_single_key"
    while frame < frames * CANDIDATE_TICKS_PER_FRAME:
        # Require the delta byte plus one complete following value before
        # interpreting the byte as a key delta. A short trailing zero byte is
        # indistinguishable from padding and remains a bounded payload tail.
        if len(data) - pos < 1 + value_bytes:
            terminal_form = "static_single_key" if len(keys) == 1 else "payload_boundary"
            break
        step = data[pos]
        pos += 1
        if step == 0:
            # A one-key vector followed by a zero delta and one complete
            # all-zero vector-sized tail is the source's static-tail pattern,
            # not an additional animated key. Preserve the bytes in the source
            # hash; only the terminal classification is static.
            zero_tail_end = pos + value_bytes
            if (len(keys) == 1 and zero_tail_end <= len(data)
                    and data[pos:zero_tail_end] == bytes(value_bytes)):
                terminal_form = "static_single_key"
            else:
                terminal_form = "zero_delta_terminal"
            break
        frame += step
        keys.append({"frame": frame, **read_value(pos)})
        pos += value_bytes
        terminal_form = "payload_boundary"
    return {"key_count": len(keys), "keys": keys, "terminal_form": terminal_form}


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
        decoded = _decode_channel(payload, row, frame_count, source_offset=row["data_start"])
        row["key_count"] = decoded["key_count"]
        row["keys"] = decoded["keys"]
        row["terminal_form"] = decoded["terminal_form"]
        row["data_sha256"] = sha256(payload)
        row["last_key_frame"] = decoded["keys"][-1]["frame"] if decoded["keys"] else None
        row["last_key_exceeds_declared_frames"] = bool(
            decoded["keys"] and decoded["keys"][-1]["frame"] > frame_count
        )
        key_counts.append(decoded["key_count"])

    channels.sort(key=lambda row: row["channel_index"])
    type_counts = Counter(row["type_name"] for row in channels)
    preserved_non_finite_counts = Counter(
        raw_bits
        for row in channels
        for key in row["keys"]
        for status, raw_bits in zip(
            key.get("component_status", []), key.get("component_raw_bits_hex", [])
        )
        if status == "non_finite_preserved"
    )
    fps = 300.0 / ticks_per_frame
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
            "key_timebase_ticks_per_frame_candidate": CANDIDATE_TICKS_PER_FRAME,
        },
        "groups": group_rows,
        "summary": {
            "channel_type_counts": dict(sorted(type_counts.items())),
            "total_decoded_keys": sum(key_counts),
            "channels_with_keys": sum(count > 0 for count in key_counts),
            "channels_last_key_beyond_declared_frames": sum(
                row["last_key_exceeds_declared_frames"] for row in channels
            ),
            "terminal_form_counts": dict(sorted(Counter(row["terminal_form"] for row in channels).items())),
            "preserved_non_finite_component_count": sum(preserved_non_finite_counts.values()),
            "preserved_non_finite_raw_marker_counts": dict(sorted(preserved_non_finite_counts.items())),
            "track_names_resolved": False,
            "bone_names_mapped": False,
            "face_rig_mapped": False,
            "real_face_pose_validated": False,
        },
        "scope": {
            "asset_family": "unclassified_gani_payload",
            "player_face_animation": None,
            "note": (
                "The GANI payload structure parsed, but clip identity and rig binding "
                "remain unclassified until matching ASK/FRIG semantics are decoded."
            ),
        },
        "channels": channels,
        "limitations": [
            "Track hashes and channel indices are preserved; no bone names are inferred without the matching FRIG/ASK rig data.",
            "Quaternion candidates use a published PES-family decode formula; the rotation convention is not validated against an X360 face rig.",
            "No retargeting, face deformation, GLB, or runtime asset is produced by this probe.",
        ],
    }

