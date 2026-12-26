#!/usr/bin/env python3
"""Compare a PES18 X360 player FACE MODEL palette with the DT13 Face ASK/FRIG map.

This is a name/index crosswalk only. It does not infer aliases, bind transforms,
runtime parenting, or production skin deformation.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
from pathlib import Path
from typing import Any


class FaceAskCrosswalkError(ValueError):
    """Invalid or inconsistent Face MODEL / ASK / FRIG evidence."""


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def read_csv(path: Path) -> list[dict[str, str]]:
    with path.open("r", encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream))


def _int_value(row: dict[str, str], key: str, *, optional: bool = False) -> int | None:
    value = row.get(key, "")
    if optional and value == "":
        return None
    try:
        return int(value)
    except (TypeError, ValueError) as exc:
        raise FaceAskCrosswalkError(f"FRIG row has invalid integer field {key}: {value!r}") from exc


def parse_frig_map(rows: list[dict[str, str]]) -> tuple[list[dict[str, Any]], dict[int, list[dict[str, Any]]], list[dict[str, Any]]]:
    if len(rows) != 59:
        raise FaceAskCrosswalkError(f"expected 59 FRIG channel rows, found {len(rows)}")

    parsed_channels = []
    channel_ids = []
    root_rows = []
    bones_by_index: dict[int, dict[str, Any]] = {}
    channels_by_bone: dict[int, list[dict[str, Any]]] = {}
    unit_to_bone: dict[int, int] = {}
    bone_to_unit: dict[int, int] = {}
    unit_types: dict[int, int] = {}
    type_names = {0: "QUAT", 3: "VECTOR3", 5: "QUAT_DIFF", 6: "VECTOR_DIFF"}
    components = {
        "QUAT": "rotation",
        "VECTOR3": "translation/vector",
        "QUAT_DIFF": "root rotation",
        "VECTOR_DIFF": "root vector",
    }

    for raw in rows:
        channel_index = _int_value(raw, "channel_index")
        unit_index = _int_value(raw, "frig_unit_index")
        unit_type = _int_value(raw, "unit_type")
        type_id = _int_value(raw, "observed_channel_type_id")
        observed_type = raw.get("observed_channel_type", "")
        component = raw.get("transform_component", "")
        if channel_index is None or channel_index < 0 or channel_index > 58:
            raise FaceAskCrosswalkError("FRIG channel index is outside 0..58")
        if unit_index is None or unit_index < 0 or unit_index > 31:
            raise FaceAskCrosswalkError("FRIG unit index is outside 0..31")
        if unit_type is None or unit_type <= 0:
            raise FaceAskCrosswalkError("FRIG unit type must be a positive integer")
        if type_names.get(type_id) != observed_type or components.get(observed_type) != component:
            raise FaceAskCrosswalkError(
                f"FRIG channel {channel_index} has inconsistent type-id/name/component metadata"
            )
        channel_ids.append(channel_index)
        previous_type = unit_types.setdefault(unit_index, unit_type)
        if previous_type != unit_type:
            raise FaceAskCrosswalkError(f"FRIG unit {unit_index} has conflicting unit types")

        name = raw.get("ask_bone_name", "")
        if name == "RIG_ROOT":
            if unit_index != 0 or channel_index not in (0, 1):
                raise FaceAskCrosswalkError("RIG_ROOT must be unit 0 and own channels 0/1")
            if raw.get("ask_bone_index", "") or raw.get("ask_parent_index", "") or raw.get("ask_parent_name", ""):
                raise FaceAskCrosswalkError("RIG_ROOT must not be represented as an ASK skin bone")
            if unit_type != 1:
                raise FaceAskCrosswalkError("RIG_ROOT unit type must remain 1")
            root_rows.append({
                "channel_index": channel_index,
                "unit_index": unit_index,
                "channel_type": observed_type,
                "component": component,
                "channel_type_id": type_id,
            })
            continue

        if not name:
            raise FaceAskCrosswalkError(f"FRIG channel {channel_index} has no ASK bone name")
        bone_index = _int_value(raw, "ask_bone_index")
        parent_index = _int_value(raw, "ask_parent_index", optional=True)
        if bone_index is None or bone_index < 0 or bone_index > 30:
            raise FaceAskCrosswalkError(f"FRIG channel {channel_index} has invalid ASK bone index")
        if unit_index == 0:
            raise FaceAskCrosswalkError("facial ASK bones cannot reuse the RIG_ROOT unit")
        if unit_index != bone_index + 1:
            raise FaceAskCrosswalkError(
                f"ASK bone {bone_index} must map to its explicit FRIG unit {bone_index + 1}, found {unit_index}"
            )
        bone = {
            "ask_bone_index": bone_index,
            "ask_bone_name": name,
            "ask_parent_index": parent_index,
            "ask_parent_name": raw.get("ask_parent_name") or None,
        }
        previous = bones_by_index.setdefault(bone_index, bone)
        if previous != bone:
            raise FaceAskCrosswalkError(f"conflicting ASK record at index {bone_index}")
        mapped_bone = unit_to_bone.setdefault(unit_index, bone_index)
        mapped_unit = bone_to_unit.setdefault(bone_index, unit_index)
        if mapped_bone != bone_index or mapped_unit != unit_index:
            raise FaceAskCrosswalkError("FRIG unit-to-ASK bone mapping is not one-to-one")
        channels_by_bone.setdefault(bone_index, []).append({
            "channel_index": channel_index,
            "unit_index": unit_index,
            "unit_type": unit_type,
            "channel_type": observed_type,
            "channel_type_id": type_id,
            "component": component,
        })

    if sorted(channel_ids) != list(range(59)):
        raise FaceAskCrosswalkError("FRIG channel indices must cover 0..58 exactly once")
    if sorted(row["channel_index"] for row in root_rows) != [0, 1]:
        raise FaceAskCrosswalkError("RIG_ROOT must be represented by channels 0 and 1 only")
    root_types = {row["channel_index"]: row["channel_type"] for row in root_rows}
    if root_types != {0: "QUAT_DIFF", 1: "VECTOR_DIFF"}:
        raise FaceAskCrosswalkError("RIG_ROOT must retain QUAT_DIFF/VECTOR_DIFF channel semantics")
    if sorted(unit_types) != list(range(32)):
        raise FaceAskCrosswalkError("FRIG units must cover 0..31 exactly once")
    if sorted(bones_by_index) != list(range(31)):
        raise FaceAskCrosswalkError("ASK bone indices must cover 0..30 exactly once")
    if sorted(unit_to_bone) != list(range(1, 32)) or len(set(unit_to_bone.values())) != 31:
        raise FaceAskCrosswalkError("FRIG facial units must map one-to-one onto the 31 ASK bones")

    names = [bones_by_index[index]["ask_bone_name"] for index in range(31)]
    if len(set(names)) != 31:
        raise FaceAskCrosswalkError("ASK bone names are not unique")
    if names[0] != "skf_head" or bones_by_index[0]["ask_parent_index"] is not None:
        raise FaceAskCrosswalkError("ASK root bone must be skf_head at index 0 with no parent")

    bones = [bones_by_index[index] for index in range(31)]
    for bone in bones:
        parent_index = bone["ask_parent_index"]
        parent_name = bone["ask_parent_name"]
        if parent_index is None:
            if bone["ask_bone_index"] != 0 or parent_name is not None:
                raise FaceAskCrosswalkError(f"unexpected parentless ASK bone: {bone['ask_bone_name']}")
        else:
            if parent_index < 0 or parent_index >= 31 or parent_index == bone["ask_bone_index"]:
                raise FaceAskCrosswalkError(f"invalid ASK parent index for {bone['ask_bone_name']}")
            if bones_by_index[parent_index]["ask_bone_name"] != parent_name:
                raise FaceAskCrosswalkError(f"ASK parent name/index mismatch for {bone['ask_bone_name']}")
    for start in range(31):
        seen = set()
        current = start
        while current is not None:
            if current in seen:
                raise FaceAskCrosswalkError(f"ASK parent cycle detected from bone index {start}")
            seen.add(current)
            current = bones_by_index[current]["ask_parent_index"]

    for index, bone in enumerate(bones):
        expected_channels = sorted(channels_by_bone.get(index, []), key=lambda row: row["channel_index"])
        if not expected_channels:
            raise FaceAskCrosswalkError(f"ASK bone {index} has no FRIG channel mapping")
        if len(expected_channels) > 2:
            raise FaceAskCrosswalkError(f"ASK bone {index} has more than two transform channels")
        channels_by_bone[index] = expected_channels

    root = [{
        "channel_index": row["channel_index"],
        "unit_index": row["unit_index"],
        "channel_type": row["channel_type"],
        "component": row["component"],
    } for row in sorted(root_rows, key=lambda row: row["channel_index"])]
    return bones, channels_by_bone, root

def build_crosswalk(
    face_audit: dict[str, Any],
    frig_rows: list[dict[str, str]],
    dt13_summary: dict[str, Any],
    frig_map_bytes: bytes,
) -> dict[str, Any]:
    face = face_audit.get("face") or {}
    palette = face.get("model_palette_bones_in_file_order")
    if not isinstance(palette, list) or not palette:
        raise FaceAskCrosswalkError(
            "face audit must contain model_palette_bones_in_file_order; rerun the updated Face-Hair audit"
        )
    palette_indices = [int(row["model_palette_index"]) for row in palette]
    if palette_indices != list(range(len(palette))):
        raise FaceAskCrosswalkError("MODEL palette indices must be contiguous and preserve file order")
    palette_names = [str(row["name"]) for row in palette]
    if len(set(palette_names)) != len(palette_names):
        raise FaceAskCrosswalkError("MODEL palette contains duplicate names")
    palette_by_name = {str(row["name"]): int(row["model_palette_index"]) for row in palette}

    active_weight_names = set(face.get("active_weight_bones", []))
    ask_bones, channels_by_bone, root_channels = parse_frig_map(frig_rows)
    player_id = str(face_audit.get("player_id") or "")
    source_path = str(face.get("source_path") or "").replace("\\", "/")
    source_parts = [part for part in source_path.split("/") if part]
    if player_id != "100117" or source_parts[-2:] != ["100117", "face_high_x360.model"]:
        raise FaceAskCrosswalkError("Phase400 crosswalk is pinned to player 100117 face_high_x360.model")
    for field in ("source_wrapper_sha256", "decoded_model_sha256"):
        digest = face.get(field, "")
        if not isinstance(digest, str) or len(digest) != 64 or any(c not in "0123456789abcdef" for c in digest.casefold()):
            raise FaceAskCrosswalkError(f"Face MODEL audit has no valid {field}")
    if not active_weight_names.issubset(set(palette_names)):
        raise FaceAskCrosswalkError("active Face weight names are not a subset of the MODEL palette")
    if len(palette) != 38 or len(active_weight_names) != 36:
        raise FaceAskCrosswalkError("player 100117 Face MODEL palette/active-weight counts differ from pinned Phase400 evidence")

    rig_summary = dt13_summary.get("face_rig", {})
    clip_summary = dt13_summary.get("face_clips", {})
    source_archive = dt13_summary.get("source_archive", {})
    if (
        source_archive.get("filename") != "dt13_x36.cpk"
        or source_archive.get("size_bytes") != 25_397_832
        or source_archive.get("sha256") != "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766"
        or rig_summary.get("ask_bone_count") != 31
        or rig_summary.get("frig_unit_count") != 32
        or rig_summary.get("frig_channel_count") != 59
        or rig_summary.get("all_gani_units_match_frig_channel_id_sets") is not True
        or rig_summary.get("all_frig_channels_0_to_58_covered") is not True
        or clip_summary.get("clip_count") != 181
        or clip_summary.get("base_clip_count") != 166
        or clip_summary.get("add_clip_count") != 15
    ):
        raise FaceAskCrosswalkError("Phase399 DT13 Face rig/source summary does not match the pinned 31/32/59 and 181-clip contract")

    pinned_assets = {
        row.get("path", "").rsplit("/", 1)[-1]: row
        for row in dt13_summary.get("pinned_face_assets", [])
        if isinstance(row, dict) and isinstance(row.get("path"), str)
    }
    expected_assets = {
        "face_anim_skel.ask": (1827, "742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad"),
        "face_render_skel.ask": (1827, "81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1"),
        "face_skel.frig": (2200, "d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a"),
    }
    for name, (size, digest) in expected_assets.items():
        asset = pinned_assets.get(name)
        if not asset or asset.get("size_bytes") != size or asset.get("sha256") != digest:
            raise FaceAskCrosswalkError(f"Phase399 summary does not pin the expected {name} payload")


    exact_rows = []
    ask_only_rows = []
    for bone in ask_bones:
        name = bone["ask_bone_name"]
        row = {
            **bone,
            "frig_channels": channels_by_bone[bone["ask_bone_index"]],
            "model_palette_index": palette_by_name.get(name),
            "model_palette_name": name if name in palette_by_name else None,
            "active_weighted_in_face_model": name in active_weight_names,
        }
        if name in palette_by_name:
            row["mapping_class"] = "exact_name_match"
            row["mapping_status"] = "exact name only; transform and runtime binding remain unverified"
            exact_rows.append(row)
        else:
            row["mapping_class"] = "ask_only_no_exact_face_palette_name"
            row["mapping_status"] = "no exact face palette name; no alias inferred"
            if name == "skf_head" and "sk_head" in palette_by_name:
                row["candidate_face_anchor"] = {
                    "model_palette_index": palette_by_name["sk_head"],
                    "model_palette_name": "sk_head",
                    "status": "candidate_only_requires_3d_rest_transform_proof",
                }
            ask_only_rows.append(row)

    ask_names = {row["ask_bone_name"] for row in ask_bones}
    face_only_rows = []
    body_anchor_rows = []
    for row in palette:
        name = str(row["name"])
        item = {
            "model_palette_index": int(row["model_palette_index"]),
            "model_palette_name": name,
            "active_weighted_in_face_model": name in active_weight_names,
        }
        if name.startswith("skf_") and name not in ask_names:
            item["mapping_class"] = "face_model_only_no_ask_track"
            item["mapping_status"] = "no exact Phase399 Face ASK bone; no animation track assigned"
            face_only_rows.append(item)
        elif name.startswith(("sk_", "dsk_")) and name not in ask_names:
            item["mapping_class"] = "body_skeleton_anchor"
            item["mapping_status"] = "body-skeleton anchor; not a Phase399 facial ASK track"
            body_anchor_rows.append(item)
        elif name not in ask_names:
            item["mapping_class"] = "other_model_palette_bone"
            item["mapping_status"] = "not assigned to the Phase399 Face ASK rig"
            body_anchor_rows.append(item)

    exact_rows.sort(key=lambda row: row["ask_bone_index"])
    ask_only_rows.sort(key=lambda row: row["ask_bone_index"])
    face_only_rows.sort(key=lambda row: row["model_palette_index"])
    body_anchor_rows.sort(key=lambda row: row["model_palette_index"])

    # The root node's two channels are deliberately not treated as a skinned bone.
    source_assets = {
        row["path"].rsplit("/", 1)[-1]: row["sha256"]
        for row in dt13_summary.get("pinned_face_assets", [])
    }
    return {
        "format": "keeyx-pes18-x360-face-model-to-dt13-ask-frig-crosswalk-v1",
        "status": "name_and_palette_index_crosswalk_completed",
        "player_id": face_audit.get("player_id"),
        "sources": {
            "face_model_path": face.get("source_path"),
            "face_model_wrapper_sha256": face.get("source_wrapper_sha256"),
            "face_model_decoded_sha256": face.get("decoded_model_sha256"),
            "dt13_archive_sha256": dt13_summary.get("source_archive", {}).get("sha256"),
            "face_anim_skel_ask_sha256": source_assets.get("face_anim_skel.ask"),
            "face_render_skel_ask_sha256": source_assets.get("face_render_skel.ask"),
            "face_skel_frig_sha256": source_assets.get("face_skel.frig"),
            "frig_channel_map_sha256": hashlib.sha256(frig_map_bytes).hexdigest(),
        },
        "counts": {
            "face_model_palette_bones": len(palette),
            "face_model_active_weight_bones": len(active_weight_names),
            "ask_bones": len(ask_bones),
            "frig_units": rig_summary["frig_unit_count"],
            "frig_channels": len(frig_rows),
            "exact_name_matches": len(exact_rows),
            "ask_only_no_exact_name": len(ask_only_rows),
            "face_model_only_no_ask_track": len(face_only_rows),
            "body_skeleton_anchors": len(body_anchor_rows),
        },
        "mapping": {
            "exact_name_matches": exact_rows,
            "ask_only_no_exact_name": ask_only_rows,
            "face_model_only_no_ask_track": face_only_rows,
            "body_skeleton_anchors": body_anchor_rows,
            "root_motion_channels": {
                "name": "RIG_ROOT",
                "channels": root_channels,
                "skin_bone": False,
            },
        },
        "gates": {
            "face_palette_order_and_indices_verified": True,
            "exact_name_crosswalk_verified": True,
            "frig_channel_indices_verified": rig_summary.get("all_frig_channels_0_to_58_covered") is True,
            "face_anim_vs_render_ask_rest_transform_equivalence_verified": False,
            "full_3d_ask_rest_transforms_verified": False,
            "face_model_bind_transform_to_ask_verified": False,
            "render_parent_equivalence_verified": False,
            "actual_face_mesh_skinning_validated": False,
            "animation_timing_runtime_verified": False,
            "production_asset_approved": False,
        },
        "limits": [
            "An exact name match is a source crosswalk, not proof of equal bind transforms or runtime parent semantics.",
            "The skf_head to sk_head relation, when present, is recorded only as a candidate and is not counted as an exact match.",
            "Face-only weighted bones remain unresolved because DT13 does not contain the matching face mesh bind data or their animation channels.",
            "RIG_ROOT motion channels are kept separate from the 31 facial ASK bones and from mesh skinning.",
            "Phase399 reports different XY rest offsets for three lower-lip bones between face_anim_skel.ask and face_render_skel.ask; these variants must not be silently substituted.",
            "The crosswalk does not validate 3D bind transforms, animation/runtime timing, posed deformation, or production readiness.",
        ],
    }


def write_csv(path: Path, report: dict[str, Any]) -> None:
    fields = [
        "mapping_class", "ask_bone_index", "ask_bone_name", "ask_parent_index",
        "ask_parent_name", "model_palette_index", "model_palette_name",
        "active_weighted_in_face_model", "frig_unit_indices", "channel_indices",
        "channel_types", "mapping_status",
    ]
    rows = []
    mapping = report["mapping"]
    for row in mapping["exact_name_matches"] + mapping["ask_only_no_exact_name"]:
        rows.append({
            "mapping_class": row["mapping_class"],
            "ask_bone_index": row["ask_bone_index"],
            "ask_bone_name": row["ask_bone_name"],
            "ask_parent_index": row["ask_parent_index"],
            "ask_parent_name": row["ask_parent_name"],
            "model_palette_index": row["model_palette_index"],
            "model_palette_name": row["model_palette_name"],
            "active_weighted_in_face_model": row["active_weighted_in_face_model"],
            "frig_unit_indices": ";".join(str(item["unit_index"]) for item in row["frig_channels"]),
            "channel_indices": ";".join(str(item["channel_index"]) for item in row["frig_channels"]),
            "channel_types": ";".join(item["channel_type"] for item in row["frig_channels"]),
            "mapping_status": row["mapping_status"],
        })
    for group in ("face_model_only_no_ask_track", "body_skeleton_anchors"):
        for row in mapping[group]:
            rows.append({
                "mapping_class": row["mapping_class"],
                "model_palette_index": row["model_palette_index"],
                "model_palette_name": row["model_palette_name"],
                "active_weighted_in_face_model": row["active_weighted_in_face_model"],
                "mapping_status": row["mapping_status"],
            })
    root = mapping["root_motion_channels"]
    rows.append({
        "mapping_class": "root_motion_not_skin_bone",
        "ask_bone_name": root["name"],
        "channel_indices": ";".join(str(item["channel_index"]) for item in root["channels"]),
        "channel_types": ";".join(item["channel_type"] for item in root["channels"]),
        "mapping_status": "root motion; intentionally separate from facial bone palette",
    })
    rows.sort(key=lambda row: (
        row.get("ask_bone_index", 10_000),
        row.get("model_palette_index", 10_000),
        row.get("mapping_class", ""),
    ))
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--face-audit", required=True, type=Path)
    parser.add_argument("--frig-map", required=True, type=Path)
    parser.add_argument("--dt13-summary", required=True, type=Path)
    parser.add_argument("--output-json", required=True, type=Path)
    parser.add_argument("--output-csv", required=True, type=Path)
    args = parser.parse_args()

    face_audit = json.loads(args.face_audit.read_text(encoding="utf-8"))
    frig_bytes = args.frig_map.read_bytes()
    frig_rows = read_csv(args.frig_map)
    dt13_summary = json.loads(args.dt13_summary.read_text(encoding="utf-8"))
    report = build_crosswalk(face_audit, frig_rows, dt13_summary, frig_bytes)
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    write_csv(args.output_csv, report)
    print(json.dumps({"player_id": report["player_id"], "counts": report["counts"], "gates": report["gates"]}, indent=2))


if __name__ == "__main__":
    main()
