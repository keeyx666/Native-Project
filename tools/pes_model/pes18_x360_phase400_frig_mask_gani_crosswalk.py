#!/usr/bin/env python3
"""Cross-check FRIG Face masks against X360 Face GANI unit activity.

Quaternion changes are measured against base_normal with the Word16-BE
candidate. Vector changes are raw big-endian-half deltas only. This tool does
not assign engine-side mask behavior, vector scale, timebase or translations.
"""
from __future__ import annotations
import argparse
import json
import math
import struct
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any

try:
    from .pes18_x360_phase400_frig_constraint_audit import audit_frig
    from .pes18_x360_phase400_gani_pose_decode import (
        decode_gani_quaternion_channels, quaternion_angle_degrees,
    )
    from .pes18_x360_phase400_gani_audit import parse_gani_bytes
except ImportError:
    from pes18_x360_phase400_frig_constraint_audit import audit_frig
    from pes18_x360_phase400_gani_pose_decode import (
        decode_gani_quaternion_channels, quaternion_angle_degrees,
    )
    from pes18_x360_phase400_gani_audit import parse_gani_bytes

Q_ACTIVITY_DEGREES = 0.5
VECTOR_ACTIVITY_RAW = 0.001
EXEMPT_UNITS = {0, 1, 31}  # root motion, face head root, NMdriverB helper


def qmul(a, b):
    x1, y1, z1, w1 = a
    x2, y2, z2, w2 = b
    return (
        w1*x2 + x1*w2 + y1*z2 - z1*y2,
        w1*y2 - x1*z2 + y1*w2 + z1*x2,
        w1*z2 + x1*y2 - y1*x2 + z1*w2,
        w1*w2 - x1*x2 - y1*y2 - z1*z2,
    )


def qconj(q):
    return (-q[0], -q[1], -q[2], q[3])


def quaternion_changed_units(clip: dict[str, Any],
                             baseline: dict[int, tuple[float, ...]],
                             threshold_degrees: float = Q_ACTIVITY_DEGREES) -> dict[int, float]:
    changed = {}
    for track in clip["quaternion_channels"]:
        unit = track["unit_index"]
        reference = baseline.get(unit)
        if reference is None:
            raise ValueError(f"{clip['label']}: base_normal has no quaternion for unit {unit}")
        maximum = max((
            quaternion_angle_degrees(qmul(tuple(q), qconj(reference)))
            for q in track["quaternions_xyzw"]
        ), default=0.0)
        if maximum > threshold_degrees:
            changed[unit] = maximum
    return changed


def decode_vector_units(blob: bytes, label: str):
    parsed = parse_gani_bytes(blob, label)
    channels = sorted(parsed["channels"], key=lambda row: row["start"])
    result = {}
    partial_tail_count = 0
    for index, channel in enumerate(channels):
        if channel["type"] not in (3, 6) or channel["component_bits"] != 16:
            continue
        end = channels[index + 1]["start"] if index + 1 < len(channels) else len(blob)
        if end <= channel["start"]:
            raise ValueError(f"{label}: empty vector payload for channel {channel['index']}")
        payload = blob[channel["start"]:end]
        if len(payload) < 6:
            raise ValueError(f"{label}: truncated vector payload for channel {channel['index']}")
        values = [struct.unpack_from(">3e", payload, 0)]
        static = bool(channel["unit_flags"] & 0x04)
        position = 6
        while not static and position < len(payload):
            step = payload[position]
            position += 1
            if step == 0:
                break
            if position + 6 > len(payload):
                # Keep the established tight-key candidate; do not invent a padding rule.
                partial_tail_count += 1
                break
            values.append(struct.unpack_from(">3e", payload, position))
            position += 6
        if not all(math.isfinite(v) for sample in values for v in sample):
            raise ValueError(f"{label}: non-finite raw vector for channel {channel['index']}")
        result[channel["group"]] = [tuple(float(v) for v in sample) for sample in values]
    return result, partial_tail_count


def vector_changed_units(current, baseline, threshold_raw: float = VECTOR_ACTIVITY_RAW):
    changed = {}
    for unit, samples in current.items():
        reference_samples = baseline.get(unit)
        if not reference_samples:
            raise ValueError(f"base_normal has no vector for unit {unit}")
        reference = reference_samples[0]
        maximum = max((math.dist(sample, reference) for sample in samples), default=0.0)
        if maximum > threshold_raw:
            changed[unit] = maximum
    return changed


def mask_activity_coverage(quaternion_units, vector_units, masks, exempt_units=EXEMPT_UNITS):
    mask_union = set().union(*masks.values()) if masks else set()
    return {
        "quaternion_outside": sorted(set(quaternion_units) - mask_union - exempt_units),
        "vector_outside": sorted(set(vector_units) - mask_union - exempt_units),
    }


def inspect_clip(path: Path, root: Path, baseline_q, baseline_v, masks):
    label = path.relative_to(root).as_posix()
    blob = path.read_bytes()
    qclip = decode_gani_quaternion_channels(blob, label)
    q_activity = quaternion_changed_units(qclip, baseline_q)
    vector_tracks, partial_vectors = decode_vector_units(blob, label)
    v_activity = vector_changed_units(vector_tracks, baseline_v)
    coverage = mask_activity_coverage(q_activity, v_activity, masks)
    return {
        "path": label,
        "category": path.parent.name,
        "frame_count": qclip["frame_count"],
        "dynamic_quaternion_units": sorted(
            row["unit_index"] for row in qclip["quaternion_channels"] if not row["static"]
        ),
        "quaternion_changed_units_vs_base_normal": sorted(q_activity),
        "vector_changed_units_vs_base_normal_raw": sorted(v_activity),
        "quaternion_units_outside_mask_union": coverage["quaternion_outside"],
        "vector_units_outside_mask_union": coverage["vector_outside"],
        "vector_tracks_with_partial_terminal_bytes": partial_vectors,
        "quaternion_max_delta_degrees": {str(k): round(v, 5) for k, v in q_activity.items()},
        "vector_max_delta_raw": {str(k): round(v, 7) for k, v in v_activity.items()},
        "mask_hits": {
            name: {
                "quaternion_units": sorted(set(q_activity) & members),
                "vector_units_raw_candidate": sorted(set(v_activity) & members),
            }
            for name, members in masks.items()
        },
    }


def audit(frig_path: Path, animation_root: Path, expected_clips: int = 181):
    frig = audit_frig(frig_path)
    masks = {
        row["name"]: set(row["active_unit_indices"])
        for row in frig["face_constraint_block"]["masks"]
    }
    paths = sorted(animation_root.rglob("*.gani"))
    if expected_clips is not None and len(paths) != expected_clips:
        raise ValueError(f"expected {expected_clips} clips, found {len(paths)}")
    baseline_path = next((path for path in paths if path.name == "base_normal.gani"), None)
    if baseline_path is None:
        raise ValueError("base_normal.gani is required as the diagnostic reference")
    baseline_blob = baseline_path.read_bytes()
    baseline_qclip = decode_gani_quaternion_channels(baseline_blob, "base_normal.gani")
    baseline_q = {
        row["unit_index"]: tuple(row["quaternions_xyzw"][0])
        for row in baseline_qclip["quaternion_channels"]
    }
    baseline_v, baseline_partial = decode_vector_units(baseline_blob, "base_normal.gani")

    rows = [inspect_clip(path, animation_root, baseline_q, baseline_v, masks) for path in paths]
    by_category = defaultdict(list)
    for row in rows:
        by_category[row["category"]].append(row)
    add_rows = by_category.get("Add", [])
    add_q_outside = [row for row in add_rows if row["quaternion_units_outside_mask_union"]]
    add_v_outside = [row for row in add_rows if row["vector_units_outside_mask_union"]]

    q_inside_counts = Counter()
    v_inside_counts = Counter()
    for row in rows:
        for name, ids in masks.items():
            q_inside_counts[(row["category"], name)] += bool(set(row["quaternion_changed_units_vs_base_normal"]) & ids)
            v_inside_counts[(row["category"], name)] += bool(set(row["vector_changed_units_vs_base_normal_raw"]) & ids)

    left, right = masks["MirrorL"], masks["MirrorR"]
    return {
        "format": "keeyx-pes18-x360-frig-mask-gani-activity-crosscheck-v1",
        "status": (
            "add_quaternion_and_vector_activity_covered_by_frig_face_groups"
            if not add_q_outside and not add_v_outside
            else "add_quaternion_activity_outside_face_groups"
            if add_q_outside
            else "add_vector_activity_outside_face_groups"
        ),
        "source": {
            "frig_sha256": frig["source"]["sha256"],
            "face_constraint_sha256": frig["face_constraint_block"]["sha256"],
            "clip_count": len(rows),
            "base_normal_sha256": baseline_qclip["sha256"],
            "base_normal_vector_tracks_with_partial_terminal_bytes": baseline_partial,
        },
        "thresholds": {
            "quaternion_delta_from_base_normal_degrees": Q_ACTIVITY_DEGREES,
            "vector_delta_from_base_normal_raw_norm": VECTOR_ACTIVITY_RAW,
            "vector_note": "BE-half raw-unit diagnostic only; no scale/timebase or physical translation meaning is asserted",
        },
        "masks": {name: sorted(members) for name, members in masks.items()},
        "mask_union": sorted(set().union(*masks.values())),
        "mirror_mask_relationship": {
            "left_unit_count": len(left), "right_unit_count": len(right),
            "intersection": sorted(left & right),
            "union_unit_count": len(left | right),
            "left_only": sorted(left - right), "right_only": sorted(right - left),
        },
        "category_summary": {
            category: {
                "clip_count": len(category_rows),
                "clips_with_q_activity_by_mask": {
                    name: q_inside_counts[(category, name)] for name in masks
                },
                "clips_with_vector_activity_raw_by_mask": {
                    name: v_inside_counts[(category, name)] for name in masks
                },
            }
            for category, category_rows in by_category.items()
        },
        "add_category_mask_crosscheck": {
            "add_clip_count": len(add_rows),
            "clips_with_quaternion_change_outside_masks": len(add_q_outside),
            "clips_with_raw_vector_change_outside_masks": len(add_v_outside),
            "outside_quaternion_examples": [
                {"clip": row["path"], "units": row["quaternion_units_outside_mask_union"]}
                for row in add_q_outside[:20]
            ],
            "outside_vector_examples": [
                {"clip": row["path"], "units": row["vector_units_outside_mask_union"]}
                for row in add_v_outside[:20]
            ],
            "unassigned_raw_vector_units": sorted({
                unit for row in add_v_outside for unit in row["vector_units_outside_mask_union"]
            }),
            "coverage_statement": (
                "All changed quaternion and raw vector units in all Add clips are covered by at least one of the five FRIG Face groups at the stated diagnostic thresholds."
                if not add_q_outside and not add_v_outside else
                "At least one Add clip has changed quaternion data outside the five Face groups."
                if add_q_outside else
                "At least one Add clip has changed raw vector data outside the five Face groups."
            ),
        },
        "sample_clips": [
            row for row in rows if Path(row["path"]).name in (
                "add_eyeblink_single.gani", "add_kuti.gani", "add_me_toji.gani",
                "add_mayu_up.gani", "base_g_head_kutiake.gani", "bitter_brwnit_talk_blink.gani",
            )
        ],
        "clips": rows,
        "runtime_semantics_proven": False,
        "vector_translation_semantics_proven": False,
        "production_playback_approved": False,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("frig", type=Path)
    parser.add_argument("animation_root", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--expected-clips", type=int, default=181)
    args = parser.parse_args()
    report = audit(args.frig, args.animation_root, args.expected_clips)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"], "clip_count": report["source"]["clip_count"],
        "add_category_mask_crosscheck": report["add_category_mask_crosscheck"],
        "mirror_mask_relationship": report["mirror_mask_relationship"],
        "runtime_semantics_proven": report["runtime_semantics_proven"],
    }, indent=2, ensure_ascii=False))
    return 0 if report["status"] == "add_quaternion_and_vector_activity_covered_by_frig_face_groups" else 2


if __name__ == "__main__":
    raise SystemExit(main())
