#!/usr/bin/env python3
"""Join original DT13 X360 Face GANI channel descriptors to the pinned FRIG/ASK map."""
from __future__ import annotations
import argparse
import csv
import hashlib
import json
from pathlib import Path

try:
    from .pes18_x360_phase400_gani_audit import parse_gani_bytes
    from .pes18_dt13_face_gani_extract import FACE_GANI_PINS
except ImportError:
    from pes18_x360_phase400_gani_audit import parse_gani_bytes
    from pes18_dt13_face_gani_extract import FACE_GANI_PINS

TYPE_NAMES = {
    0: "QUAT", 1: "FLOAT", 2: "VECTOR2", 3: "VECTOR3",
    4: "VECTOR4", 5: "QUAT_DIFF", 6: "VECTOR_DIFF",
}

class FaceGaniCrosswalkError(ValueError):
    pass

def read_frig_map(path: Path):
    with path.open("r", encoding="utf-8", newline="") as stream:
        rows = list(csv.DictReader(stream))
    if len(rows) != 59:
        raise FaceGaniCrosswalkError(f"expected 59 FRIG channels, found {len(rows)}")
    by_channel = {}
    for row in rows:
        index = int(row["channel_index"])
        if index in by_channel or not 0 <= index < 59:
            raise FaceGaniCrosswalkError("FRIG channel indices must cover 0..58 exactly once")
        row = dict(row)
        for key in ("channel_index", "frig_unit_index", "unit_type", "observed_channel_type_id"):
            row[key] = int(row[key])
        row["ask_bone_index"] = int(row["ask_bone_index"]) if row["ask_bone_index"] else None
        row["ask_parent_index"] = int(row["ask_parent_index"]) if row["ask_parent_index"] else None
        by_channel[index] = row
    if set(by_channel) != set(range(59)):
        raise FaceGaniCrosswalkError("FRIG map has a channel gap")
    return by_channel

def validate_channel_join(channel: dict, mapping: dict, groups: dict):
    index = channel["index"]
    expected_type = mapping["observed_channel_type_id"]
    if channel["type"] != expected_type:
        raise FaceGaniCrosswalkError(
            f"channel {index} type {channel['type']} != FRIG type {expected_type}"
        )
    expected_unit = mapping["frig_unit_index"]
    if channel["group"] != expected_unit:
        raise FaceGaniCrosswalkError(
            f"channel {index} GANI group {channel['group']} != FRIG unit {expected_unit}"
        )
    if channel["group"] not in groups or groups[channel["group"]]["segment_count"] <= 0:
        raise FaceGaniCrosswalkError(f"channel {index} points at an invalid/empty track group")
    return True

def build_clip_report(path: Path, rig_map: dict[int, dict]):
    data = path.read_bytes()
    pin = next((value for key, value in FACE_GANI_PINS.items() if Path(key).name == path.name), None)
    if pin is None:
        raise FaceGaniCrosswalkError(f"not an approved pinned Face GANI sample: {path.name}")
    actual_hash = hashlib.sha256(data).hexdigest()
    if len(data) != pin["size_bytes"] or actual_hash != pin["sha256"]:
        raise FaceGaniCrosswalkError(f"{path.name}: source size/SHA-256 differs from the DT13 pin")
    parsed = parse_gani_bytes(data, path.name)
    channels = parsed["channels"]
    if len(channels) != 59 or {row["index"] for row in channels} != set(range(59)):
        raise FaceGaniCrosswalkError(f"{path.name}: expected exact GANI channel set 0..58")
    groups = {row["index"]: row for row in parsed["groups"]}
    if len(groups) != 32 or set(groups) != set(range(32)):
        raise FaceGaniCrosswalkError(f"{path.name}: expected 32 GANI track groups / FRIG units")
    rows = []
    for channel in channels:
        index = channel["index"]
        mapping = rig_map[index]
        try:
            validate_channel_join(channel, mapping, groups)
        except FaceGaniCrosswalkError as exc:
            raise FaceGaniCrosswalkError(f"{path.name}: {exc}") from exc
        rows.append({
            "channel_index": index,
            "frig_unit_index": mapping["frig_unit_index"],
            "ask_bone_index": mapping["ask_bone_index"],
            "ask_bone_name": mapping["ask_bone_name"],
            "ask_parent_index": mapping["ask_parent_index"],
            "ask_parent_name": mapping["ask_parent_name"],
            "transform_component": mapping["transform_component"],
            "role": mapping["role"],
            "gani_track_hash": f"0x{channel['track_hash']:08x}",
            "unit_flags": channel["unit_flags"],
            "channel_type_id": channel["type"],
            "channel_type": TYPE_NAMES[channel["type"]],
            "component_bits": channel["component_bits"],
            "static": channel["static"],
            "key_count": channel["key_count"],
            "max_tick": channel["max_tick"],
            "terminal": channel["terminal"],
            "first_raw_value": channel["first_raw_value"],
            "last_raw_value": channel["last_raw_value"],
        })
    return {
        "source": {"file": path.name, "size_bytes": len(data), "sha256": actual_hash,
                   "release_tag": "leeyx-body-v11", "archive": "dt13_x36.cpk"},
        "motion": {"frame_count": parsed["frame_count"], "raw_rate_hex": parsed["rate_raw_hex"],
                   "track_group_count": parsed["group_count"], "channel_count": parsed["channel_count"]},
        "mapping": {"method": "GANI group/channel index -> exact FRIG unit/channel -> ASK bone record",
                    "channel_index_used_as_bone_index": False,
                    "channels_joined": len(rows), "rows": rows},
        "activity": {
            "static_channel_count": sum(bool(r["static"]) for r in rows),
            "multi_key_channel_count": sum(r["key_count"] > 1 for r in rows),
            "single_key_channel_count": sum(r["key_count"] == 1 for r in rows),
            "ask_bones_with_multi_key_channels": sorted({r["ask_bone_name"] for r in rows
                if r["ask_bone_name"] != "RIG_ROOT" and r["key_count"] > 1}),
            "components_with_multi_key_channels": sorted({r["transform_component"] for r in rows
                if r["key_count"] > 1}),
        },
        "limits": [
            "GANI quaternion fields are preserved as raw packed Theta/axis/sign values; no XYZ axis mapping or angle convention is inferred.",
            "GANI VECTOR3 values are decoded as big-endian raw values; translation units and scale remain unresolved.",
            "ASK bind quaternion table interpretation is not presumed by this channel crosswalk.",
            "No actual mesh deformation or production asset is generated by this tool.",
        ],
    }

def write_csv(path: Path, reports):
    fields = ["clip", "channel_index", "frig_unit_index", "ask_bone_index", "ask_bone_name",
              "ask_parent_index", "ask_parent_name", "transform_component", "role", "gani_track_hash",
              "unit_flags", "channel_type_id", "channel_type", "component_bits", "static",
              "key_count", "max_tick", "terminal", "first_raw_value", "last_raw_value"]
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        for report in reports:
            for row in report["mapping"]["rows"]:
                row = dict(row)
                row["clip"] = report["source"]["file"]
                writer.writerow(row)

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("files", nargs="+", type=Path)
    ap.add_argument("--frig-map", type=Path, required=True)
    ap.add_argument("--output-json", type=Path, required=True)
    ap.add_argument("--output-csv", type=Path, required=True)
    args = ap.parse_args()
    rig = read_frig_map(args.frig_map)
    reports = [build_clip_report(path, rig) for path in args.files]
    out = {
        "format": "keeyx-pes18-x360-face-gani-frig-ask-crosswalk-v1",
        "status": "SOURCE_HASHED_GANI_CHANNELS_JOINED_TO_FRIG_ASK_MAP_TRANSFORM_SEMANTICS_OPEN",
        "source_archive_sha256": "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766",
        "clip_count": len(reports),
        "all_clips_have_59_exact_channel_joins": all(r["mapping"]["channels_joined"] == 59 for r in reports),
        "clips": reports,
        "production_mesh_skinning_validated": False,
        "production_asset_approved": False,
    }
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(out, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    write_csv(args.output_csv, reports)
    print(json.dumps({"status": out["status"], "clip_count": len(reports),
                      "per_clip_activity": [{"clip": r["source"]["file"], **r["activity"]} for r in reports]}, indent=2))
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
