#!/usr/bin/env python3
"""Evidence-first PES18 player boot mapping, material and rig audit."""
from __future__ import annotations

import argparse
import hashlib
import json
import struct
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any

try:
    from .pes18_face_hair_structural_audit import decode_wesys
    from .pes18_playersuit_skin_glb_export import read_entry_payload
except ImportError:
    from pes18_face_hair_structural_audit import decode_wesys
    from pes18_playersuit_skin_glb_export import read_entry_payload

BOOT_ROOT = "common/character0/model/character/boots"
BOOT_LIST = f"{BOOT_ROOT}/BootsList.bin"
BODY_SKL = "common/character1/model/character/body/body.skl"
SHARED_STAIN = "common/character1/model/character/boots/boots_stain_g.DDS"
EXPECTED_ROLES = ("DiffuseMap", "NormalMap", "SpecularMap")


class BootsAuditError(ValueError):
    pass


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def parse_boots_list_payload(payload: bytes) -> dict[str, Any]:
    """Parse the PES18 big-endian 8-byte player -> boots model table."""
    if not payload or len(payload) % 8:
        raise BootsAuditError(f"BootsList record geometry invalid: {len(payload)} bytes")
    rows = [struct.unpack_from(">IHH", payload, offset) for offset in range(0, len(payload), 8)]
    player_ids = [row[0] for row in rows]
    if any(a >= b for a, b in zip(player_ids, player_ids[1:])):
        raise BootsAuditError("BootsList player IDs are not strictly increasing")
    if len(set(player_ids)) != len(player_ids):
        raise BootsAuditError("BootsList contains duplicate player IDs")
    if any(reserved != 0 for _, _, reserved in rows):
        raise BootsAuditError("BootsList reserved uint16 field is nonzero")
    return {
        "record_size": 8,
        "record_count": len(rows),
        "player_id_sorted_unique": True,
        "record_layout": ["player_id:uint32be", "boots_model_code:uint16be", "reserved:uint16be"],
        "rows": rows,
    }


def find_boots_model_code(table: dict[str, Any], player_id: int) -> dict[str, int]:
    matches = [row for row in table["rows"] if row[0] == player_id]
    if len(matches) != 1:
        raise BootsAuditError(f"expected exactly one BootsList row for player {player_id}, found {len(matches)}")
    pid, code, reserved = matches[0]
    if code <= 0 or code > 9999:
        raise BootsAuditError(f"boots model code outside folder-code bounds: {code}")
    return {"player_id": pid, "boots_model_code": code, "reserved": reserved}


def parse_boots_mtl(data: bytes, expected_code: int) -> dict[str, Any]:
    try:
        root = ET.fromstring(data.decode("utf-8", "strict"))
    except (UnicodeDecodeError, ET.ParseError) as exc:
        raise BootsAuditError(f"invalid boots MTL XML: {exc}") from exc
    if root.tag != "materialset":
        raise BootsAuditError(f"unexpected boots MTL root: {root.tag!r}")
    mats = []
    for material in root.findall("material"):
        if material.get("shader") != "Boots":
            raise BootsAuditError(f"unsupported boots shader: {material.get('shader')!r}")
        samplers = {}
        for sampler in material.findall("sampler"):
            name, path = sampler.get("name"), sampler.get("path")
            if not name or not path or name in samplers:
                raise BootsAuditError(f"invalid or duplicate boots sampler: {name!r}")
            samplers[name] = dict(sampler.attrib)
        for role in EXPECTED_ROLES:
            if role not in samplers:
                raise BootsAuditError(f"material {material.get('name')} missing {role}")
        for role in EXPECTED_ROLES:
            value = samplers[role].get("srgb")
            if value not in ("0", "1"):
                raise BootsAuditError(f"material {material.get('name')} {role} has invalid sRGB {value!r}")
        mats.append({
            "name": material.get("name", ""),
            "shader": material.get("shader"),
            "samplers": samplers,
            "states": {s.get("name"): s.get("value") for s in material.findall("state")},
        })
    names = {m["name"] for m in mats}
    required = {"Boots_Game_mat", "Boots_Game_Alpha_mat"}
    if not required.issubset(names):
        raise BootsAuditError(f"boots game material variants missing: {sorted(required - names)}")
    expected = {
        "DiffuseMap": f"./k{expected_code:04d}_c.dds",
        "NormalMap": f"./k{expected_code:04d}_n.dds",
        "SpecularMap": f"./k{expected_code:04d}_sr.dds",
    }
    for material in mats:
        for role, path in expected.items():
            if material["samplers"][role].get("path") != path:
                raise BootsAuditError(
                    f"{material['name']} {role} points to {material['samplers'][role].get('path')!r}, expected {path!r}"
                )
    stain_paths = sorted({
        material["samplers"]["Stain"]["path"]
        for material in mats if "Stain" in material["samplers"]
    })
    if not stain_paths:
        raise BootsAuditError("boots game materials do not reference the required shared Stain texture")
    return {
        "material_count": len(mats),
        "materials": mats,
        "shared_stain_paths": stain_paths,
        "game_materials_present": required.issubset(names),
        "expected_local_texture_paths": expected,
    }


def parse_boots_edit_mtl(data: bytes, expected_code: int) -> dict[str, Any]:
    """Validate EDIT shader material names and all six ek#### DDS references."""
    try:
        root = ET.fromstring(data.decode("utf-8", "strict"))
    except (UnicodeDecodeError, ET.ParseError) as exc:
        raise BootsAuditError(f"invalid boots EDIT MTL XML: {exc}") from exc
    if root.tag != "materialset":
        raise BootsAuditError(f"unexpected boots EDIT MTL root: {root.tag!r}")

    expected_materials = {
        "Boots_Edit_mat": "base",
        "Boots_Inner_Edit_mat": "inner",
        "Boots_Edit_Alpha_mat": "base",
    }
    observed: dict[str, dict[str, Any]] = {}
    for material in root.findall("material"):
        name = material.get("name", "")
        if name not in expected_materials or name in observed:
            raise BootsAuditError(f"unexpected or duplicate boots EDIT material: {name!r}")
        if material.get("shader") != "Boots":
            raise BootsAuditError(f"unsupported boots EDIT shader: {material.get('shader')!r}")
        samplers: dict[str, dict[str, str]] = {}
        for sampler in material.findall("sampler"):
            sampler_name, path = sampler.get("name"), sampler.get("path")
            if not sampler_name or not path or sampler_name in samplers:
                raise BootsAuditError(f"invalid or duplicate boots EDIT sampler: {sampler_name!r}")
            samplers[sampler_name] = dict(sampler.attrib)
        for role in EXPECTED_ROLES:
            if role not in samplers:
                raise BootsAuditError(f"{name} missing {role}")
        variant = expected_materials[name]
        prefix = f"ek{expected_code:04d}" + ("i" if variant == "inner" else "")
        expected_paths = {
            "DiffuseMap": f"./{prefix}_c.dds",
            "NormalMap": f"./{prefix}_n.dds",
            "SpecularMap": f"./{prefix}_sr.dds",
        }
        for role, expected_path in expected_paths.items():
            observed_path = samplers[role].get("path")
            if observed_path != expected_path:
                raise BootsAuditError(
                    f"{name} {role} points to {observed_path!r}, expected {expected_path!r}"
                )
            if samplers[role].get("srgb") not in ("0", "1"):
                raise BootsAuditError(f"{name} {role} has invalid sRGB flag")
        observed[name] = {
            "shader": material.get("shader"),
            "samplers": samplers,
            "states": {s.get("name"): s.get("value") for s in material.findall("state")},
            "expected_local_texture_paths": expected_paths,
        }

    required = set(expected_materials)
    if set(observed) != required:
        raise BootsAuditError(
            f"boots EDIT material variants mismatch: missing={sorted(required-set(observed))}, "
            f"unexpected={sorted(set(observed)-required)}"
        )
    texture_paths = sorted({
        item["path"]
        for material in observed.values()
        for role, item in material["samplers"].items()
        if role in EXPECTED_ROLES
    })
    if len(texture_paths) != 6:
        raise BootsAuditError(f"expected six unique boots EDIT texture paths, found {len(texture_paths)}")
    return {
        "material_count": len(observed),
        "materials": observed,
        "material_variants_present": True,
        "expected_texture_paths": texture_paths,
    }


def validate_dds_mip_chain(data: bytes) -> dict[str, Any]:
    if len(data) < 128 or data[:4] != b"DDS ":
        raise BootsAuditError("DDS signature/header missing")
    header_size, flags, height, width, pitch, depth, mip_count = struct.unpack_from("<7I", data, 4)
    pf_size, pf_flags = struct.unpack_from("<2I", data, 76)
    fourcc = data[84:88].decode("ascii", "strict")
    if header_size != 124 or pf_size != 32 or width <= 0 or height <= 0:
        raise BootsAuditError("invalid DDS header constants or dimensions")
    if fourcc not in ("DXT1", "DXT3", "DXT5"):
        raise BootsAuditError(f"unsupported DDS FourCC {fourcc!r}")
    mip_count = max(1, mip_count)
    block_bytes = 8 if fourcc == "DXT1" else 16
    expected_sizes = []
    w, h = width, height
    for _ in range(mip_count):
        expected_sizes.append(max(1, (w + 3) // 4) * max(1, (h + 3) // 4) * block_bytes)
        w, h = max(1, w // 2), max(1, h // 2)
    expected_payload = sum(expected_sizes)
    if len(data) - 128 != expected_payload:
        raise BootsAuditError(
            f"DDS mip payload mismatch: expected {expected_payload}, got {len(data) - 128}"
        )
    return {
        "width": width, "height": height, "fourcc": fourcc, "mip_count": mip_count,
        "bytes": len(data), "top_mip_bytes": expected_sizes[0],
        "full_mip_payload_bytes": expected_payload, "mip_payload_exact": True,
        "sha256": sha256(data), "header_pixel_format_flags": pf_flags,
    }


def _extract(cpk_path: Path, inventory: dict[str, Any], path: str) -> tuple[bytes, Any, Any]:
    return read_entry_payload(
        cpk_path, inventory["header_values"], inventory["directory_entries"], path
    )


def _save_source(out: Path, label: str, raw: bytes, decoded: bytes) -> dict[str, Any]:
    raw_path = out / "source-wesys" / label
    decoded_path = out / "decoded" / label
    raw_path.parent.mkdir(parents=True, exist_ok=True)
    decoded_path.parent.mkdir(parents=True, exist_ok=True)
    raw_path.write_bytes(raw)
    decoded_path.write_bytes(decoded)
    return {
        "raw_source_path": str(raw_path.relative_to(out)),
        "raw_bytes": len(raw), "raw_sha256": sha256(raw),
        "decoded_path": str(decoded_path.relative_to(out)),
        "decoded_bytes": len(decoded), "decoded_sha256": sha256(decoded),
    }


def summarize_edit_boot_model(model: dict[str, Any], skeleton: dict[str, Any]) -> dict[str, Any]:
    """Classify an EDIT MODEL as rigged or static without inventing a skeleton."""
    if not bool(model.get("validated")) or model.get("model_version") != 19:
        raise BootsAuditError("boots_edit.MODEL v19 structural validation failed")

    bone_names = model.get("bone_names")
    if isinstance(bone_names, list) and bone_names:
        return {
            "rig_status": "body_skl_hierarchy_audited",
            **analyze_hierarchy(model, skeleton),
        }

    geometries = model.get("geometries", [])
    meshes = model.get("meshes", [])
    geometry_rows = []
    for index, row in enumerate(geometries):
        positions = row.get("_positions")
        bounds = None
        if isinstance(positions, list) and positions:
            minimum = [min(float(point[axis]) for point in positions) for axis in range(3)]
            maximum = [max(float(point[axis]) for point in positions) for axis in range(3)]
            bounds = {
                "min": minimum,
                "max": maximum,
                "center": [(minimum[axis] + maximum[axis]) * 0.5 for axis in range(3)],
                "extent": [maximum[axis] - minimum[axis] for axis in range(3)],
            }
        geometry_rows.append({
            "geometry_index": index,
            "vertex_count": row.get("vertex_count"),
            "triangle_count": row.get("triangle_count"),
            "skinning_present": row.get("skinning_present"),
            "skinning_descriptor_status": row.get("skinning_descriptor_status", "unknown"),
            "weight_sum_min": row.get("weight_sum_min"),
            "weight_sum_max": row.get("weight_sum_max"),
            "position_bounds": bounds,
        })
    descriptor_statuses = [
        str(row.get("skinning_descriptor_status", "unknown"))
        for row in geometries if isinstance(row, dict)
    ]
    active_histograms = [
        hist
        for geometry in geometries if isinstance(geometry, dict)
        for hist in geometry.get("active_bone_index_histograms", [])
        if isinstance(hist, dict)
    ]
    has_active_weights = any(
        bool(hist.get("active_local_to_global_bone_counts"))
        for hist in active_histograms
    )
    return {
        "rig_status": "unskinned_edit_mesh_candidate",
        "structural_model_validated": True,
        "model_version": model.get("model_version"),
        "bone_name_count": 0,
        "bone_matrix_count": int(model.get("bone_matrix_count", 0)),
        "geometry_count": int(model.get("geometry_count", len(geometries))),
        "mesh_count": int(model.get("mesh_count", len(meshes))),
        "geometries": geometry_rows,
        "meshes": [
            {
                "mesh_index": index,
                "geometry_index": row.get("geometry_index"),
                "bone_group_size": row.get("bone_group_size"),
                "material_pointer_nonzero": row.get("material_pointer_nonzero"),
            }
            for index, row in enumerate(meshes)
        ],
        "skinning_descriptor_statuses": descriptor_statuses,
        "has_active_skin_weights": has_active_weights,
        "all_skinning_descriptors_resolved": all(
            status in ("complete", "not_present") for status in descriptor_statuses
        ),
        "body_skl_bone_count": None,
        "model_palette_bones_matching_body_skl": 0,
        "model_palette_bones_missing_from_body_skl": [],
        "active_weight_bones": [],
        "active_weight_bones_missing_from_body_skl": [],
        "all_active_weight_bones_present_in_body_skl": False,
        "all_model_palette_bones_present_in_body_skl": False,
        "model_palette_parent_chain_ancestors_missing": [],
        "all_model_palette_parent_ancestors_present": False,
        "body_skl_parent_edges_for_model_palette": [],
        "gates": {
            "model_is_unskinned_edit_mesh": True,
            "rigged_skin_deformation_verified": False,
            "rigid_foot_joint_attachment_verified": False,
            "renderer_transform_space_verified": False,
            "original_animation_deformation_verified": False,
            "production_asset_approved": False,
        },
        "limits": (
            "boots_edit.model has no MODEL bone-name palette. It is retained as an unskinned "
            "edit-mesh candidate only. A static preview or rigid foot-joint attachment must not "
            "be claimed until its local origin, scale, orientation, foot-joint transform and "
            "in-match renderer attachment are independently validated."
        ),
    }


def build_audit(
    dt32_cpk: Path,
    dt32_inventory_path: Path,
    dt33_cpk: Path,
    dt33_inventory_path: Path,
    player_id: int,
    edit_boots_id: int | None,
    output_dir: Path,
) -> dict[str, Any]:
    dt32_inv = json.loads(dt32_inventory_path.read_text(encoding="utf-8"))
    dt33_inv = json.loads(dt33_inventory_path.read_text(encoding="utf-8"))
    for cpk, inv in ((dt32_cpk, dt32_inv), (dt33_cpk, dt33_inv)):
        if inv.get("size_bytes") not in (None, cpk.stat().st_size):
            raise BootsAuditError(f"{cpk.name}: inventory size differs from CPK source")
    output_dir.mkdir(parents=True, exist_ok=True)

    body_skl_decoded, body_source, body_skl_raw = _extract(dt32_cpk, dt32_inv, BODY_SKL)
    if decode_wesys(body_skl_raw, BODY_SKL) != body_skl_decoded:
        raise BootsAuditError("body.skl WESYS wrapper and extracted payload disagree")
    body_skl_info = _save_source(output_dir, "body.skl.wesys", body_skl_raw, body_skl_decoded)
    body_skl_path = output_dir / "source-wesys" / "body.skl.wesys"

    boots_list_decoded, boots_list_source, boots_list_raw = _extract(dt33_cpk, dt33_inv, BOOT_LIST)
    if decode_wesys(boots_list_raw, BOOT_LIST) != boots_list_decoded:
        raise BootsAuditError("BootsList WESYS wrapper and extracted payload disagree")
    _save_source(output_dir, "BootsList.bin.wesys", boots_list_raw, boots_list_decoded)
    table = parse_boots_list_payload(boots_list_decoded)
    mapping = find_boots_model_code(table, player_id)
    code = mapping["boots_model_code"]
    folder = f"k{code:04d}"
    model_path = f"{BOOT_ROOT}/{folder}/boots.model"
    mtl_path = f"{BOOT_ROOT}/{folder}/boots.mtl"
    edit_model_path = f"{BOOT_ROOT}/{folder}/boots_edit.model"
    edit_mtl_path = f"{BOOT_ROOT}/{folder}/boots_edit.mtl"

    boots_model_decoded, boots_model_source, boots_model_raw = _extract(dt33_cpk, dt33_inv, model_path)
    if decode_wesys(boots_model_raw, model_path) != boots_model_decoded:
        raise BootsAuditError("boots.model WESYS wrapper and extracted payload disagree")
    model_info = _save_source(output_dir, "boots.model.wesys", boots_model_raw, boots_model_decoded)

    boots_mtl_decoded, boots_mtl_source, boots_mtl_raw = _extract(dt33_cpk, dt33_inv, mtl_path)
    if decode_wesys(boots_mtl_raw, mtl_path) != boots_mtl_decoded:
        raise BootsAuditError("boots.mtl WESYS wrapper and extracted payload disagree")
    _save_source(output_dir, "boots.mtl.wesys", boots_mtl_raw, boots_mtl_decoded)
    parsed_mtl = parse_boots_mtl(boots_mtl_decoded, code)

    boots_edit_decoded, boots_edit_source, boots_edit_raw = _extract(
        dt33_cpk, dt33_inv, edit_model_path
    )
    if decode_wesys(boots_edit_raw, edit_model_path) != boots_edit_decoded:
        raise BootsAuditError("boots_edit.model WESYS wrapper and extracted payload disagree")
    edit_model_info = _save_source(
        output_dir, "boots_edit.model.wesys", boots_edit_raw, boots_edit_decoded
    )

    boots_edit_mtl_decoded, boots_edit_mtl_source, boots_edit_mtl_raw = _extract(
        dt33_cpk, dt33_inv, edit_mtl_path
    )
    if decode_wesys(boots_edit_mtl_raw, edit_mtl_path) != boots_edit_mtl_decoded:
        raise BootsAuditError("boots_edit.mtl WESYS wrapper and extracted payload disagree")
    edit_mtl_info = _save_source(
        output_dir, "boots_edit.mtl.wesys", boots_edit_mtl_raw, boots_edit_mtl_decoded
    )
    parsed_edit_mtl = parse_boots_edit_mtl(boots_edit_mtl_decoded, code)

    texture_files = {
        f"k{code:04d}_c.dds": f"{BOOT_ROOT}/{folder}/k{code:04d}_c.dds",
        f"k{code:04d}_n.dds": f"{BOOT_ROOT}/{folder}/k{code:04d}_n.dds",
        f"k{code:04d}_sr.dds": f"{BOOT_ROOT}/{folder}/k{code:04d}_sr.dds",
    }
    textures = {}
    for filename, path in texture_files.items():
        decoded, source, raw = _extract(dt33_cpk, dt33_inv, path)
        if decode_wesys(raw, path) != decoded:
            raise BootsAuditError(f"{path}: WESYS wrapper and extracted DDS disagree")
        _save_source(output_dir, filename + ".wesys", raw, decoded)
        textures[filename] = {
            "source_path": path, "source": source,
            **validate_dds_mip_chain(decoded),
        }

    edit_texture_files = {
        f"ek{code:04d}_c.dds": f"{BOOT_ROOT}/{folder}/ek{code:04d}_c.dds",
        f"ek{code:04d}_n.dds": f"{BOOT_ROOT}/{folder}/ek{code:04d}_n.dds",
        f"ek{code:04d}_sr.dds": f"{BOOT_ROOT}/{folder}/ek{code:04d}_sr.dds",
        f"ek{code:04d}i_c.dds": f"{BOOT_ROOT}/{folder}/ek{code:04d}i_c.dds",
        f"ek{code:04d}i_n.dds": f"{BOOT_ROOT}/{folder}/ek{code:04d}i_n.dds",
        f"ek{code:04d}i_sr.dds": f"{BOOT_ROOT}/{folder}/ek{code:04d}i_sr.dds",
    }
    edit_textures = {}
    for filename, path in edit_texture_files.items():
        decoded, source, raw = _extract(dt33_cpk, dt33_inv, path)
        if decode_wesys(raw, path) != decoded:
            raise BootsAuditError(f"{path}: WESYS wrapper and extracted EDIT DDS disagree")
        _save_source(output_dir, filename + ".wesys", raw, decoded)
        edit_textures[filename] = {
            "source_path": path, "source": source,
            **validate_dds_mip_chain(decoded),
        }

    shared_stain_decoded, shared_stain_source, shared_stain_raw = _extract(dt32_cpk, dt32_inv, SHARED_STAIN)
    if decode_wesys(shared_stain_raw, SHARED_STAIN) != shared_stain_decoded:
        raise BootsAuditError("shared Stain WESYS wrapper and extracted DDS disagree")
    _save_source(output_dir, "boots_stain_g.DDS.wesys", shared_stain_raw, shared_stain_decoded)
    shared_stain = {
        "source_path": SHARED_STAIN, "source": shared_stain_source,
        **validate_dds_mip_chain(shared_stain_decoded),
    }

    try:
        from .pes2018_wesys_skl_parser import parse as parse_skeleton
    except ImportError:
        from pes2018_wesys_skl_parser import parse as parse_skeleton
    body_skl_report = parse_skeleton(body_skl_path)

    # The model audit helper expects a decoded MODEL and the parsed body.skl table.
    try:
        from .pes18_face_hair_structural_audit import analyze_hierarchy
        from .pes2018_model_structarray_probe import inspect as inspect_model
    except ImportError:
        from pes18_face_hair_structural_audit import analyze_hierarchy
        from pes2018_model_structarray_probe import inspect as inspect_model
    temp_model = output_dir / "decoded" / "boots.model"
    temp_model.parent.mkdir(parents=True, exist_ok=True)
    temp_model.write_bytes(boots_model_decoded)
    model_data = inspect_model(temp_model)
    hierarchy = analyze_hierarchy(model_data, body_skl_report)

    temp_edit_model = output_dir / "decoded" / "boots_edit.model"
    temp_edit_model.write_bytes(boots_edit_decoded)
    edit_model_data = inspect_model(
        temp_edit_model, include_buffers=True, allow_incomplete_skinning=True
    )
    edit_hierarchy = summarize_edit_boot_model(edit_model_data, body_skl_report)

    report = {
        "format": "keeyx-pes18-player-boots-audit-v1",
        "status": "player_boot_model_mapped_and_source_assets_audited",
        "player_id": player_id,
        "edit_save_boots_id": edit_boots_id,
        "identity_note": (
            "BootsList is keyed by player ID and resolves the runtime boot model folder. "
            "The EDIT boots_id is a separate field/namespace and is not treated as the k#### folder code."
        ),
        "boots_list": {
            "source_path": BOOT_LIST, "source": boots_list_source,
            "decoded_sha256": sha256(boots_list_decoded),
            "record_size": table["record_size"], "record_count": table["record_count"],
            "player_id_sorted_unique": table["player_id_sorted_unique"],
            "matched_record": mapping, "folder": folder, "record_layout": table["record_layout"],
        },
        "boots_model": {
            "source_path": model_path, "source": boots_model_source, **model_info,
            **hierarchy,
        },
        "boots_material": {
            "source_path": mtl_path, "source": boots_mtl_source,
            **parsed_mtl,
        },
        "boots_edit_model": {
            "source_path": edit_model_path,
            "source": edit_model_info,
            **edit_hierarchy,
        },
        "boots_edit_material": {
            "source_path": edit_mtl_path,
            "source": boots_edit_mtl_source,
            **edit_mtl_info,
            **parsed_edit_mtl,
            "decoded_sha256": sha256(boots_edit_mtl_decoded),
            "decoded_bytes": len(boots_edit_mtl_decoded),
        },
        "boots_textures": textures,
        "boots_edit_textures": edit_textures,
        "shared_stain_texture": shared_stain,
        "body_skeleton": {
            "source_path": BODY_SKL, "source": body_source,
            "source_sha256": body_skl_info["raw_sha256"],
            "decoded_sha256": body_skl_info["decoded_sha256"],
            "bone_count": body_skl_report["header"]["bone_count"],
            "root_count": body_skl_report["validation"]["root_count"],
            "parent_chains_acyclic": body_skl_report["validation"]["parent_chains_acyclic"],
        },
        "gates": {
            "player_to_boots_model_mapping_verified": True,
            "boots_model_structurally_validated": bool(model_data.get("validated")),
            "all_boots_active_weights_map_to_body_skl": hierarchy["all_active_weight_bones_present_in_body_skl"],
            "boots_parent_chain_resolves_in_full_body_skl": (
                hierarchy["all_model_palette_bones_present_in_body_skl"]
                and body_skl_report["validation"]["parent_chains_acyclic"]
            ),
            "boots_model_local_palette_contains_all_ancestors": hierarchy["all_model_palette_parent_ancestors_present"],
            "boots_weight_descriptors_resolved": hierarchy["all_skinning_descriptors_resolved"],
            "boots_edit_model_structurally_validated": bool(edit_model_data.get("validated")),
            "boots_edit_active_weights_map_to_body_skl": edit_hierarchy["all_active_weight_bones_present_in_body_skl"],
            "boots_edit_parent_chain_resolves_in_full_body_skl": (
                edit_hierarchy["all_model_palette_bones_present_in_body_skl"]
                and body_skl_report["validation"]["parent_chains_acyclic"]
            ),
            "boots_edit_palette_contains_all_ancestors": edit_hierarchy["all_model_palette_parent_ancestors_present"],
            "boots_edit_weight_descriptors_resolved": edit_hierarchy["all_skinning_descriptors_resolved"],
            "boots_edit_inverse_body_reference_candidate": (
                edit_hierarchy.get("model_vs_inverse_body_skl_matrix_crosswalk", {})
                .get("all_compared_bones_within_tolerance", False)
            ),
            "boots_shader_equivalent_filament_material_verified": False,
            "original_animation_deformation_verified": False,
            "complete_player_glb_approved": False,
        },
        "limitations": [
            "The EDIT boots_id is reported but is not equated with the BootsList model code. The authoritative runtime mapping is player ID -> BootsList model code.",
            "The source Boots shader semantics are preserved as MTL evidence; Filament shader equivalence is not claimed.",
            "The original PES18 animation tracks and posed boots deformation are not validated in this report.",
            "boots_edit.model is separately audited against body.skl but is not approved for renderer use unless its ancestor, bind-transform, shader and animated deformation gates pass.",
            "This report does not create or approve a production player GLB, registry entry, or roster entry.",
        ],
    }
    report_path = output_dir / "player-boots-audit.json"
    report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dt32-cpk", required=True, type=Path)
    parser.add_argument("--dt32-inventory", required=True, type=Path)
    parser.add_argument("--dt33-cpk", required=True, type=Path)
    parser.add_argument("--dt33-inventory", required=True, type=Path)
    parser.add_argument("--player-id", required=True, type=int)
    parser.add_argument("--edit-boots-id", type=int, default=None)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    result = build_audit(
        args.dt32_cpk, args.dt32_inventory, args.dt33_cpk, args.dt33_inventory,
        args.player_id, args.edit_boots_id, args.output
    )
    print(json.dumps({
        "player_id": result["player_id"],
        "boots_model_folder": result["boots_list"]["folder"],
        "boots_bones": result["boots_model"]["bone_name_count"],
        "boots_meshes": result["boots_model"]["mesh_count"],
        "boots_geometries": result["boots_model"]["geometry_count"],
        "boots_structural_validated": result["gates"]["boots_model_structurally_validated"],
        "body_skl_active_weight_match": result["gates"]["all_boots_active_weights_map_to_body_skl"],
        "production_glb_approved": result["gates"]["complete_player_glb_approved"],
        "output": str(args.output / "player-boots-audit.json"),
    }, indent=2))


if __name__ == "__main__":
    main()
