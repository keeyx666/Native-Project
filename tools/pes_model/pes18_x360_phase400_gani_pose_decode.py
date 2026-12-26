#!/usr/bin/env python3
"""Evidence-only Word16-BE quaternion and vector decoder for PES2018 X360 Face GANI."""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
from pathlib import Path

try:
    from .pes18_x360_phase400_gani_audit import parse_gani_bytes
except ImportError:
    from pes18_x360_phase400_gani_audit import parse_gani_bytes


class PoseDecodeError(ValueError):
    pass


class Word16BEBitReader:
    """Read low-to-high bits inside successive big-endian uint16 words."""

    def __init__(self, data: bytes):
        self.data = data
        self.bit = 0

    @property
    def remaining(self) -> int:
        return len(self.data) * 8 - self.bit

    def read(self, count: int) -> int:
        if count < 0:
            raise PoseDecodeError("negative bit count")
        if self.bit + count > len(self.data) * 8:
            raise PoseDecodeError(f"truncated BE16 bitstream at bit {self.bit}")
        value = 0
        for index in range(count):
            offset = (self.bit // 16) * 2
            if offset + 2 > len(self.data):
                raise PoseDecodeError(f"truncated BE16 word at bit {self.bit}")
            word = int.from_bytes(self.data[offset:offset + 2], "big")
            value |= ((word >> (self.bit % 16)) & 1) << index
            self.bit += 1
        return value


def dequantize_quaternion(raw, signs, bits: int):
    theta, axis_y, axis_z = raw
    mask = float((1 << bits) - 1)
    x = axis_y / mask
    y = axis_z / mask
    z = (1.0 - x) - y
    length = math.sqrt(x * x + y * y + z * z)
    if not math.isfinite(length) or length < 1e-12:
        raise PoseDecodeError("degenerate packed quaternion axis")
    half_angle = (theta / mask) * (math.pi * 0.5)
    scale = math.sin(half_angle) / length
    q = (
        x * scale * (-1.0 if signs[0] else 1.0),
        y * scale * (-1.0 if signs[1] else 1.0),
        z * scale * (-1.0 if signs[2] else 1.0),
        math.cos(half_angle),
    )
    if not all(math.isfinite(v) for v in q):
        raise PoseDecodeError("non-finite decoded quaternion")
    return q


def decode_quaternion_track(payload: bytes, component_bits: int, *, static: bool, frame_count: int):
    if component_bits not in (12, 20):
        raise PoseDecodeError(f"unsupported quaternion component width {component_bits}")
    reader = Word16BEBitReader(payload)
    frames, quaternions, raw_keys = [], [], []
    tick = 0

    def read_key():
        raw = tuple(reader.read(component_bits) for _ in range(3))
        signs = tuple(reader.read(1) for _ in range(3))
        quaternions.append(dequantize_quaternion(raw, signs, component_bits))
        raw_keys.append({
            "theta_raw": raw[0],
            "axis_y_raw": raw[1],
            "axis_z_raw": raw[2],
            "sign_bits": list(signs),
        })
        frames.append(tick)

    read_key()
    if not static:
        guard = 0
        while tick < frame_count:
            delta = reader.read(8)
            if delta == 0:
                raise PoseDecodeError(f"zero quaternion delta before frameCount ({tick} < {frame_count})")
            tick += delta
            if tick > frame_count:
                raise PoseDecodeError(f"quaternion key tick {tick} exceeds frameCount {frame_count}")
            read_key()
            guard += 1
            if guard > frame_count + 1:
                raise PoseDecodeError("unreasonable quaternion key count")
        if tick != frame_count:
            raise PoseDecodeError(f"last quaternion key tick {tick} != frameCount {frame_count}")

    norm_error = max(
        (abs(math.sqrt(sum(v * v for v in q)) - 1.0) for q in quaternions),
        default=0.0,
    )
    if norm_error > 1e-5:
        raise PoseDecodeError(f"quaternion norm error {norm_error:g}")
    return {
        "frames": frames,
        "quaternions_xyzw": [list(q) for q in quaternions],
        "raw_keys": raw_keys,
        "bits_consumed": reader.bit,
        "trailing_bits": reader.remaining,
        "max_norm_error": norm_error,
        "static": static,
    }


def decode_vector_track(payload: bytes, component_bits: int, *, static: bool, frame_count: int):
    """Decode packed Vector3 keys from the same BE16-word bitstream as rotations.

    Each key is three IEEE-754 binary16 values; the following 8-bit frame delta
    is read from the same bit cursor. Values stay in source units: no scale,
    coordinate conversion, or skinning interpretation is applied here.
    """
    if component_bits != 16:
        raise PoseDecodeError(f"unsupported Face Vector3 component width {component_bits}; expected 16")
    if frame_count < 0:
        raise PoseDecodeError("negative frameCount")
    reader = Word16BEBitReader(payload)
    frames, vectors, raw_keys = [], [], []
    tick = 0

    def read_key():
        raw = tuple(reader.read(16) for _ in range(3))
        values = tuple(struct.unpack(">e", value.to_bytes(2, "big"))[0] for value in raw)
        if not all(math.isfinite(value) for value in values):
            raise PoseDecodeError(f"non-finite Vector3 key at frame {tick}")
        vectors.append(values)
        raw_keys.append([f"0x{value:04x}" for value in raw])
        frames.append(tick)

    read_key()
    if not static:
        guard = 0
        while tick < frame_count:
            delta = reader.read(8)
            if delta == 0:
                raise PoseDecodeError(f"zero Vector3 delta before frameCount ({tick} < {frame_count})")
            tick += delta
            if tick > frame_count:
                raise PoseDecodeError(f"Vector3 key tick {tick} exceeds frameCount {frame_count}")
            read_key()
            guard += 1
            if guard > frame_count + 1:
                raise PoseDecodeError("unreasonable Vector3 key count")
        if tick != frame_count:
            raise PoseDecodeError(f"last Vector3 key tick {tick} != frameCount {frame_count}")

    return {
        "frames": frames,
        "vectors_xyz_source_units": [list(v) for v in vectors],
        "raw_keys_be16": raw_keys,
        "bits_consumed": reader.bit,
        "trailing_bits": reader.remaining,
        "static": static,
    }


def quaternion_angle_degrees(q):
    scalar = max(-1.0, min(1.0, abs(float(q[3]))))
    return math.degrees(2.0 * math.acos(scalar))


def _channel_payload(blob: bytes, channels: list[dict], index: int):
    channel = channels[index]
    end = channels[index + 1]["start"] if index + 1 < len(channels) else len(blob)
    if end <= channel["start"]:
        raise PoseDecodeError(f"channel {channel['index']}: empty payload")
    return blob[channel["start"]:end]


def decode_gani_transform_channels(blob: bytes, label: str = "<memory>"):
    parsed = parse_gani_bytes(blob, label)
    channels = sorted(parsed["channels"], key=lambda row: row["start"])
    quaternion_rows, vector_rows = [], []
    for index, channel in enumerate(channels):
        segment_type = channel["type"]
        if segment_type not in (0, 3, 5, 6):
            raise PoseDecodeError(f"channel {channel['index']}: unexpected Face segment type {segment_type}")
        payload = _channel_payload(blob, channels, index)
        static = bool(channel["unit_flags"] & 0x04)
        if segment_type in (0, 5):
            decoded = decode_quaternion_track(
                payload, channel["component_bits"], static=static,
                frame_count=parsed["frame_count"],
            )
            quaternion_rows.append({
                "unit_index": channel["group"],
                "channel_index": channel["index"],
                "segment_type": segment_type,
                "component_bits": channel["component_bits"],
                "unit_flags": channel["unit_flags"],
                **decoded,
            })
        else:
            decoded = decode_vector_track(
                payload, channel["component_bits"], static=static,
                frame_count=parsed["frame_count"],
            )
            vector_rows.append({
                "unit_index": channel["group"],
                "channel_index": channel["index"],
                "segment_type": segment_type,
                "component_bits": channel["component_bits"],
                "unit_flags": channel["unit_flags"],
                **decoded,
            })
    return {
        "label": label,
        "sha256": hashlib.sha256(blob).hexdigest(),
        "frame_count": parsed["frame_count"],
        "group_count": parsed["group_count"],
        "channel_count": parsed["channel_count"],
        "quaternion_channels": quaternion_rows,
        "vector_channels": vector_rows,
    }


def decode_gani_quaternion_channels(blob: bytes, label: str = "<memory>"):
    """Compatibility wrapper preserving the original dictionary return shape."""
    clip = decode_gani_transform_channels(blob, label)
    return {
        "label": clip["label"],
        "sha256": clip["sha256"],
        "frame_count": clip["frame_count"],
        "group_count": clip["group_count"],
        "channel_count": clip["channel_count"],
        "quaternion_channels": clip["quaternion_channels"],
    }


def audit_directory(directory: Path, expected_clips: int = 181):
    paths = sorted(directory.rglob("*.gani"))
    if expected_clips is not None and len(paths) != expected_clips:
        raise PoseDecodeError(f"expected {expected_clips} Face GANI clips, found {len(paths)}")

    clips, errors = [], []
    q_dynamic = q_static = q_keys = 0
    v_dynamic = v_static = v_keys = 0
    vector_components = []
    for path in paths:
        label = path.relative_to(directory).as_posix()
        try:
            clip = decode_gani_transform_channels(path.read_bytes(), label)
            q_dynamic += sum(not row["static"] for row in clip["quaternion_channels"])
            q_static += sum(row["static"] for row in clip["quaternion_channels"])
            q_keys += sum(len(row["frames"]) for row in clip["quaternion_channels"])
            v_dynamic += sum(not row["static"] for row in clip["vector_channels"])
            v_static += sum(row["static"] for row in clip["vector_channels"])
            v_keys += sum(len(row["frames"]) for row in clip["vector_channels"])
            vector_components.extend(
                abs(value)
                for row in clip["vector_channels"]
                for vector in row["vectors_xyz_source_units"]
                for value in vector
            )
            clips.append(clip)
        except Exception as exc:
            errors.append({"path": label, "error": str(exc)})

    if errors:
        return {
            "format": "keeyx-pes18-x360-phase400-gani-word16be-transform-candidate-v1",
            "status": "partial",
            "clip_count": len(paths),
            "decoded_clip_count": len(clips),
            "decode_error_count": len(errors),
            "errors": errors[:100],
            "production_playback_approved": False,
        }

    finite = sorted(vector_components)
    def percentile(q):
        if not finite:
            return None
        position = (len(finite) - 1) * q
        lo, hi = math.floor(position), math.ceil(position)
        return finite[lo] if lo == hi else finite[lo] * (hi - position) + finite[hi] * (position - lo)

    by_name = {Path(clip["label"]).name: clip for clip in clips}

    def sample(filename, unit, kind):
        clip = by_name.get(filename)
        if clip is None:
            return None
        rows = clip["quaternion_channels"] if kind == "rotation" else clip["vector_channels"]
        matches = [row for row in rows if row["unit_index"] == unit]
        if len(matches) != 1:
            return {"clip": filename, "unit_index": unit, "track_count": len(matches)}
        row = matches[0]
        if kind == "rotation":
            angles = [quaternion_angle_degrees(value) for value in row["quaternions_xyzw"]]
            return {
                "clip": filename, "unit_index": unit, "channel_index": row["channel_index"],
                "static": row["static"], "key_count": len(row["frames"]),
                "first_tick": row["frames"][0], "last_tick": row["frames"][-1],
                "min_angle_degrees": min(angles), "max_angle_degrees": max(angles),
                "first_quaternion_xyzw": row["quaternions_xyzw"][0],
            }
        return {
            "clip": filename, "unit_index": unit, "channel_index": row["channel_index"],
            "static": row["static"], "key_count": len(row["frames"]),
            "first_tick": row["frames"][0], "last_tick": row["frames"][-1],
            "first_vector_source_units": row["vectors_xyz_source_units"][0],
            "last_vector_source_units": row["vectors_xyz_source_units"][-1],
        }

    return {
        "format": "keeyx-pes18-x360-phase400-gani-word16be-transform-candidate-v1",
        "status": "all_rotation_and_vector_tracks_decode_exact_frame_span",
        "bit_order": "LSB-first within successive big-endian 16-bit words",
        "rotation_decode": "packed theta/axis/sign fields; quaternion dequantization remains a candidate composition",
        "vector_decode": "three BE16 IEEE-754 binary16 components per key; 8-bit delta from the same Word16BE bitstream",
        "clip_count": len(paths),
        "decoded_clip_count": len(clips),
        "decode_error_count": 0,
        "rotation_channels": {
            "dynamic": q_dynamic, "static": q_static, "total_keys": q_keys,
            "dynamic_tracks_ending_exactly_at_frame_count": q_dynamic,
        },
        "vector_channels": {
            "dynamic": v_dynamic, "static": v_static, "total_keys": v_keys,
            "dynamic_tracks_ending_exactly_at_frame_count": v_dynamic,
            "source_value_abs_median": percentile(0.50),
            "source_value_abs_p95": percentile(0.95),
            "source_value_abs_p99": percentile(0.99),
            "source_value_abs_max": finite[-1] if finite else None,
            "note": "raw source units only; no scale, axis conversion, hierarchy application, or skinning implied",
        },
        "controlled_samples": {
            "base_normal_jaw_rotation": sample("base_normal.gani", 2, "rotation"),
            "base_jaw_open_rotation": sample("base_g_head_kutiake.gani", 2, "rotation"),
            "blink_orbicularis_right_vector": sample("add_eyeblink_single.gani", 9, "vector"),
            "blink_orbicularis_left_vector": sample("add_eyeblink_single.gani", 10, "vector"),
            "mouth_lower_lip_vector": sample("base_g_head_kutiake.gani", 11, "vector"),
        },
        "translation_tracks_applied": False,
        "actual_face_skinning_validated": False,
        "production_playback_approved": False,
        "clips": [{
            "path": clip["label"],
            "sha256": clip["sha256"],
            "frame_count": clip["frame_count"],
            "group_count": clip["group_count"],
            "channel_count": clip["channel_count"],
            "quaternion_channel_count": len(clip["quaternion_channels"]),
            "quaternion_key_count": sum(len(row["frames"]) for row in clip["quaternion_channels"]),
            "vector_channel_count": len(clip["vector_channels"]),
            "vector_key_count": sum(len(row["frames"]) for row in clip["vector_channels"]),
        } for clip in clips],
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input_dir", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--expected-clips", type=int, default=181)
    args = parser.parse_args()
    report = audit_directory(args.input_dir, args.expected_clips)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        key: report.get(key) for key in (
            "status", "clip_count", "decoded_clip_count", "decode_error_count",
            "rotation_channels", "vector_channels", "controlled_samples",
            "translation_tracks_applied", "actual_face_skinning_validated",
            "production_playback_approved",
        )
    }, indent=2, ensure_ascii=False))
    return 0 if report.get("status") == "all_rotation_and_vector_tracks_decode_exact_frame_span" else 2


if __name__ == "__main__":
    raise SystemExit(main())
