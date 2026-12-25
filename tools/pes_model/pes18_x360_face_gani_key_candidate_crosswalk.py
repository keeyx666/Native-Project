#!/usr/bin/env python3
"""Preserve full original Face GANI keys and compare PES-family quaternion candidates to ASK bind."""
from __future__ import annotations
import argparse
import hashlib
import json
import math
import struct
from pathlib import Path

try:
    from .pes18_x360_phase400_gani_audit import parse_gani_bytes
    from .pes18_dt13_face_gani_extract import FACE_GANI_PINS
    from .pes18_x360_face_gani_frig_crosswalk import read_frig_map
except ImportError:
    from pes18_x360_phase400_gani_audit import parse_gani_bytes
    from pes18_dt13_face_gani_extract import FACE_GANI_PINS
    from pes18_x360_face_gani_frig_crosswalk import read_frig_map

SOURCE_PATHS = {
    "add_eyeblink_single.gani":
        "common/anime/FoxAnim/Face/Animations/Add/add_eyeblink_single.gani",
    "add_kuti.gani":
        "common/anime/FoxAnim/Face/Animations/Add/add_kuti.gani",
    "head_brwup_grit_eyc.gani":
        "common/anime/FoxAnim/Face/Animations/Base/head_brwup_grit_eyc.gani",
}
VECTOR_COMPONENTS = {1: 1, 2: 2, 3: 3, 4: 4, 6: 3}

class FaceGaniKeyDecodeError(ValueError):
    pass

class BitReader:
    def __init__(self, payload: bytes):
        self.payload = payload
        self.bit = 0

    @property
    def remaining(self):
        return len(self.payload) * 8 - self.bit

    def read(self, count: int):
        if count < 0 or self.bit + count > len(self.payload) * 8:
            raise FaceGaniKeyDecodeError("packed quaternion read exceeded payload bounds")
        value = 0
        for i in range(count):
            value |= ((self.payload[self.bit >> 3] >> (self.bit & 7)) & 1) << i
            self.bit += 1
        return value

def packed_quaternion_candidate(reader: BitReader, bits: int):
    denominator = 1 << bits
    raw = {
        "theta_raw": reader.read(bits),
        "axis_y_raw": reader.read(bits),
        "axis_z_raw": reader.read(bits),
        "axis_sign_bits": [reader.read(1), reader.read(1), reader.read(1)],
    }
    # PES-family reference decoders use 2**bits, not (2**bits)-1.
    # The field layout is independently pinned for X360; axis/sign semantics remain candidate-only.
    fractions = [raw["theta_raw"] / denominator, raw["axis_y_raw"] / denominator,
                 raw["axis_z_raw"] / denominator]
    z_share = 1.0 - fractions[1] - fractions[2]
    axis_length = math.sqrt(fractions[1]**2 + fractions[2]**2 + z_share**2)
    half_angle = fractions[0] * math.pi / 2.0
    scale = math.sin(half_angle) / axis_length if axis_length > 1e-9 else 0.0
    signs = raw["axis_sign_bits"]
    candidate = [
        (-1.0 if signs[0] else 1.0) * fractions[1] * scale,
        (-1.0 if signs[1] else 1.0) * fractions[2] * scale,
        (-1.0 if signs[2] else 1.0) * z_share * scale,
        math.cos(half_angle),
    ]
    raw["quaternion_candidate_xyzw"] = candidate
    raw["candidate_norm"] = math.sqrt(sum(v*v for v in candidate))
    return raw

def decode_full_track(payload: bytes, channel: dict, frame_count: int):
    """Decode every key with Phase400's raw endian/bit contracts; preserve the quaternion formula as candidate."""
    kind = channel["type"]
    bits = channel["component_bits"]
    static = bool(channel["unit_flags"] & 0x04)
    keys = []
    tick = 0
    if kind in (0, 5):
        if bits not in (12, 20):
            raise FaceGaniKeyDecodeError(f"unsupported packed quaternion width {bits}")
        reader = BitReader(payload)
        first = packed_quaternion_candidate(reader, bits)
        keys.append({"frame": 0, "raw": first})
        terminal = "static" if static else "payload_end"
        while not static and reader.remaining >= 8:
            step = reader.read(8)
            if step == 0:
                terminal = "zero_step"
                break
            if reader.remaining < 3 * bits + 3:
                terminal = "partial_key_or_padding"
                break
            tick += step
            keys.append({"frame": tick, "raw": packed_quaternion_candidate(reader, bits)})
        consumed_bits = reader.bit
    elif kind in VECTOR_COMPONENTS:
        if bits not in (16, 32):
            raise FaceGaniKeyDecodeError(f"unsupported vector component width {bits}")
        components = VECTOR_COMPONENTS[kind]
        scalar = "e" if bits == 16 else "f"
        value_bytes = components * (bits // 8)
        if len(payload) < value_bytes:
            raise FaceGaniKeyDecodeError("truncated first vector key")
        def read_value(pos):
            values = struct.unpack_from(">" + scalar * components, payload, pos)
            if not all(math.isfinite(v) for v in values):
                raise FaceGaniKeyDecodeError("non-finite big-endian vector scalar")
            return [float(v) for v in values]
        keys.append({"frame": 0, "value": read_value(0)})
        pos = value_bytes
        terminal = "static" if static else "payload_end"
        while not static and pos < len(payload):
            step = payload[pos]
            if step == 0:
                terminal = "zero_step"
                pos += 1
                break
            if pos + 1 + value_bytes > len(payload):
                terminal = "partial_key_or_padding"
                break
            tick += step
            keys.append({"frame": tick, "value": read_value(pos + 1)})
            pos += 1 + value_bytes
        consumed_bits = pos * 8
    else:
        raise FaceGaniKeyDecodeError(f"unsupported channel type {kind}")
    return {"keys": keys, "key_count": len(keys), "max_tick": tick,
            "terminal": terminal, "consumed_bits": consumed_bits}

def quaternion_angle_degrees(a, b):
    na = math.sqrt(sum(v*v for v in a))
    nb = math.sqrt(sum(v*v for v in b))
    if na <= 0 or nb <= 0:
        raise FaceGaniKeyDecodeError("zero-length quaternion")
    dot = abs(sum(x*y for x,y in zip(a,b)) / (na*nb))
    return math.degrees(2.0 * math.acos(max(0.0, min(1.0, dot))))

def validate_channel_join(channel, mapping, groups):
    index = channel["index"]
    if channel["group"] != mapping["frig_unit_index"]:
        raise FaceGaniKeyDecodeError(
            f"channel {index}: GANI group {channel['group']} != FRIG unit {mapping['frig_unit_index']}"
        )
    if channel["type"] != mapping["observed_channel_type_id"]:
        raise FaceGaniKeyDecodeError(
            f"channel {index}: GANI type {channel['type']} != FRIG type {mapping['observed_channel_type_id']}"
        )
    if channel["group"] not in groups or groups[channel["group"]]["segment_count"] <= 0:
        raise FaceGaniKeyDecodeError(f"channel {index}: missing/empty GANI group")
    return True

def decode_clip(path: Path, rig_map, bind_quaternions):
    data = path.read_bytes()
    source_path = SOURCE_PATHS.get(path.name)
    if source_path is None:
        raise FaceGaniKeyDecodeError(f"not an explicitly pinned Face GANI sample: {path.name}")
    pin = FACE_GANI_PINS[source_path]
    digest = hashlib.sha256(data).hexdigest()
    if len(data) != pin["size_bytes"] or digest != pin["sha256"]:
        raise FaceGaniKeyDecodeError(f"{path.name}: original DT13 source pin mismatch")
    parsed = parse_gani_bytes(data, source_path)
    channels = parsed["channels"]
    if len(channels) != 59 or {c["index"] for c in channels} != set(range(59)):
        raise FaceGaniKeyDecodeError(f"{path.name}: expected all 59 channel indices")
    groups = {g["index"]: g for g in parsed["groups"]}
    if len(groups) != 32 or set(groups) != set(range(32)):
        raise FaceGaniKeyDecodeError(f"{path.name}: expected 32 GANI groups/FRIG units")
    ordered = sorted(channels, key=lambda c: c["start"])
    ends = {}
    for i, channel in enumerate(ordered):
        ends[channel["start"]] = ordered[i+1]["start"] if i+1 < len(ordered) else len(data)
    rows = []
    for channel in channels:
        mapping = rig_map[channel["index"]]
        validate_channel_join(channel, mapping, groups)
        end = ends[channel["start"]]
        if end <= channel["start"]:
            raise FaceGaniKeyDecodeError(f"{path.name}: channel {channel['index']} has empty payload")
        payload = data[channel["start"]:end]
        decoded = decode_full_track(payload, channel, parsed["frame_count"])
        # The independent Phase400 decoder is the source-layout gate. Require exact key count, time and endpoint parity.
        if decoded["key_count"] != channel["key_count"] or decoded["max_tick"] != channel["max_tick"]:
            raise FaceGaniKeyDecodeError(f"{path.name}: full-key decoder disagrees with Phase400 key census at channel {channel['index']}")
        if decoded["keys"]:
            def comparable(key):
                if "raw" in key:
                    raw = key["raw"]
                    return {name: raw[name] for name in (
                        "theta_raw", "axis_y_raw", "axis_z_raw", "axis_sign_bits"
                    )}
                return tuple(key["value"])
            first = comparable(decoded["keys"][0])
            last = comparable(decoded["keys"][-1])
            expected_first = channel["first_raw_value"]
            expected_last = channel["last_raw_value"]
            if "raw" not in decoded["keys"][0]:
                expected_first, expected_last = tuple(expected_first), tuple(expected_last)
            if first != expected_first or last != expected_last:
                raise FaceGaniKeyDecodeError(f"{path.name}: full-key decoder disagrees with Phase400 raw endpoints at channel {channel['index']}")
        keys = decoded["keys"]
        qkeys = [k for k in keys if "raw" in k]
        vector_keys = [k for k in keys if "value" in k]
        bind_q = bind_quaternions.get(mapping["ask_bone_name"])
        comparison = None
        if qkeys and bind_q is not None:
            first_q = qkeys[0]["raw"]["quaternion_candidate_xyzw"]
            last_q = qkeys[-1]["raw"]["quaternion_candidate_xyzw"]
            comparison = {
                "first_candidate_to_render_ask_bind_degrees": quaternion_angle_degrees(first_q, bind_q),
                "last_candidate_to_render_ask_bind_degrees": quaternion_angle_degrees(last_q, bind_q),
                "first_candidate_to_identity_degrees": quaternion_angle_degrees(first_q, [0,0,0,1]),
                "last_candidate_to_identity_degrees": quaternion_angle_degrees(last_q, [0,0,0,1]),
            }
        vector_summary = None
        if vector_keys:
            first_v = vector_keys[0]["value"]
            last_v = vector_keys[-1]["value"]
            delta = [b-a for a,b in zip(first_v,last_v)]
            vector_summary = {"first": first_v, "last": last_v, "last_minus_first": delta,
                              "delta_length": math.sqrt(sum(v*v for v in delta))}
        rows.append({
            "channel_index": channel["index"],
            "frig_unit_index": mapping["frig_unit_index"],
            "ask_bone_index": mapping["ask_bone_index"],
            "ask_bone_name": mapping["ask_bone_name"],
            "ask_parent_index": mapping["ask_parent_index"],
            "ask_parent_name": mapping["ask_parent_name"],
            "transform_component": mapping["transform_component"],
            "role": mapping["role"],
            "track_hash": f"0x{channel['track_hash']:08x}",
            "unit_flags": channel["unit_flags"],
            "channel_type_id": channel["type"],
            "component_bits": channel["component_bits"],
            "static": bool(channel["unit_flags"] & 0x04),
            "key_count": decoded["key_count"],
            "max_tick": decoded["max_tick"],
            "terminal": decoded["terminal"],
            "keys": keys,
            "render_bind_candidate_comparison": comparison,
            "vector_endpoint_summary": vector_summary,
            "source_data_sha256": hashlib.sha256(payload).hexdigest(),
        })
    animated = [r for r in rows if r["key_count"] > 1 and r["ask_bone_name"] != "RIG_ROOT"]
    rotation_rows = [r for r in rows if r["transform_component"] == "rotation"]
    compared = [r for r in rotation_rows if r["render_bind_candidate_comparison"]]
    result = {
        "source": {"path": source_path, "file": path.name, "size_bytes": len(data), "sha256": digest},
        "motion": {"frame_count": parsed["frame_count"], "rate_raw_hex": parsed["rate_raw_hex"],
                   "track_group_count": parsed["group_count"], "channel_count": parsed["channel_count"]},
        "decode": {
            "key_count": sum(r["key_count"] for r in rows),
            "channel_count": len(rows),
            "animated_channel_count": sum(r["key_count"] > 1 for r in rows),
            "animated_rotation_channel_count": sum(r["key_count"] > 1 and r["transform_component"] == "rotation" for r in rows),
            "animated_vector_channel_count": sum(r["key_count"] > 1 and r["transform_component"] != "rotation" for r in rows),
            "animated_bone_names": sorted({r["ask_bone_name"] for r in animated}),
            "max_candidate_quaternion_norm_error": max(
                (abs(math.sqrt(sum(v*v for v in key["raw"]["quaternion_candidate_xyzw"]))-1.0)
                 for row in rows for key in row["keys"] if "raw" in key), default=None),
        },
        "bind_candidate_comparison": {
            "rotation_channels_with_render_bind_candidate": len(compared),
            "first_key_matches_render_bind_under_0_01_degrees": sum(
                r["render_bind_candidate_comparison"]["first_candidate_to_render_ask_bind_degrees"] <= 0.01 for r in compared),
            "first_key_matches_identity_under_0_01_degrees": sum(
                r["render_bind_candidate_comparison"]["first_candidate_to_identity_degrees"] <= 0.01 for r in compared),
            "note": "comparison uses a PES-family candidate decode; not yet validated against the game runtime axis/sign convention",
        },
        "channels": rows,
    }
    return result

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("files", nargs="+", type=Path)
    ap.add_argument("--frig-map", type=Path, required=True)
    ap.add_argument("--ask-bind-report", type=Path, required=True)
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    rig = read_frig_map(args.frig_map)
    ask = json.loads(args.ask_bind_report.read_text(encoding="utf-8"))
    render = ask["variants"]["face_render_skel.ask"]
    bind = {r["ask_bone_name_candidate"]: r["xyzw"] for r in render["rows"]}
    clips = [decode_clip(p, rig, bind) for p in args.files]
    report = {
        "format": "keeyx-pes18-x360-face-gani-full-key-candidate-crosswalk-v1",
        "status": "FULL_KEYS_DECODED_AND_JOINED_TO_FRIG_ASK_BIND_CANDIDATE_SEMANTICS_OPEN",
        "source_archive_sha256": "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766",
        "clip_count": len(clips),
        "all_177_channels_joined": all(x["decode"]["channel_count"] == 59 for x in clips),
        "clips": clips,
        "limits": [
            "X360 GANI raw field/key decoding follows Phase400 big-endian vector and LSB-first packed quaternion evidence; candidate fractions use the PES-family 2**bits denominator.",
            "The quaternion-to-xyzw mapping is only a PES-family candidate formula; no engine axis/sign convention is asserted.",
            "Render ASK bind comparison covers only the 27 table entries; lower-lip/eyelid helper semantics remain unresolved.",
            "Vector values are preserved as big-endian raw source units; coordinate basis and translation scale remain unresolved.",
            "Frame tick/rate and interpolation are not claimed as a runtime timebase.",
            "This is not an actual CPU skinned-mesh deformation or renderer capture.",
        ],
        "production_mesh_skinning_validated": False,
        "production_asset_approved": False,
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({"status": report["status"], "clips": [
        {"file": x["source"]["file"], **x["decode"], **x["bind_candidate_comparison"]} for x in clips
    ]}, indent=2))
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
