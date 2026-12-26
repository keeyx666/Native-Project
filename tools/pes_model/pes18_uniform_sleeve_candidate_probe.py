#!/usr/bin/env python3
"""Audit DT35 sleeve/collar candidates against DT32 shirt and arm reference rigs."""
from __future__ import annotations
import argparse, hashlib, json, tempfile
from pathlib import Path
from typing import Any
try:
    from .pes18_playersuit_skin_glb_export import read_entry_payload
    from .pes2018_model_structarray_probe import inspect as inspect_model
except ImportError:
    from pes18_playersuit_skin_glb_export import read_entry_payload
    from pes2018_model_structarray_probe import inspect as inspect_model

CANDIDATES = {
    "arm_cap": ("dt32", "common/character1/model/character/body/arm_cap.model"),
    "shirt_out": ("dt32", "common/character1/model/character/uniform/nocloth/shirt_out.model"),
    "sleeve_short_001": ("dt35", "common/character0/model/character/uniform/nocloth/sleeve_short_001.model"),
    "sleeve_short_cap_001": ("dt35", "common/character0/model/character/uniform/nocloth/sleeve_short_cap_001.model"),
    "sleeve_half_001": ("dt35", "common/character0/model/character/uniform/nocloth/sleeve_half_001.model"),
    "sleeve_half_cap_001": ("dt35", "common/character0/model/character/uniform/nocloth/sleeve_half_cap_001.model"),
    "collar_001": ("dt35", "common/character0/model/character/uniform/nocloth/collar_001.model"),
}

def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def matrix_crosswalk(reference: dict[str, Any], candidate: dict[str, Any]) -> dict[str, Any]:
    ref = {r.get("bone_name"): r.get("raw_float32_values", r.get("values", []))
           for r in reference.get("bone_matrices_in_file_order", []) if r.get("bone_name")}
    cand = {r.get("bone_name"): r.get("raw_float32_values", r.get("values", []))
            for r in candidate.get("bone_matrices_in_file_order", []) if r.get("bone_name")}
    common = sorted(set(ref) & set(cand))
    rows = []
    for name in common:
        a, b = ref[name], cand[name]
        if len(a) == len(b):
            rows.append({"bone": name, "max_abs_delta": max((abs(float(x)-float(y)) for x,y in zip(a,b)), default=0.0)})
    return {
        "reference_bone_count": len(ref), "candidate_bone_count": len(cand),
        "common_bone_count": len(rows), "reference_only": sorted(set(ref)-set(cand)),
        "candidate_only": sorted(set(cand)-set(ref)),
        "max_common_inverse_bind_abs_delta": max((r["max_abs_delta"] for r in rows), default=None),
        "rows": rows,
    }

def sleeve_bind_compatibility(name: str, model_validated: bool,
                              arm_crosswalk: dict[str, Any], shirt_crosswalk: dict[str, Any]) -> dict[str, Any]:
    is_sleeve = name.startswith("sleeve_")
    arm_ok = (
        is_sleeve and model_validated
        and arm_crosswalk["common_bone_count"] >= 4
        and arm_crosswalk["max_common_inverse_bind_abs_delta"] is not None
        and arm_crosswalk["max_common_inverse_bind_abs_delta"] <= 5e-5
    )
    shirt_ok = (
        is_sleeve and model_validated
        and shirt_crosswalk["common_bone_count"] >= 10
        and shirt_crosswalk["max_common_inverse_bind_abs_delta"] is not None
        and shirt_crosswalk["max_common_inverse_bind_abs_delta"] <= 5e-5
    )
    return {"arm_bind_compatible": arm_ok, "shirt_bind_compatible": shirt_ok,
            "bind_compatible_candidate": shirt_ok}

def summarize_model(model: dict[str, Any]) -> dict[str, Any]:
    geometries = []
    for i, g in enumerate(model.get("geometries", [])):
        positions = g.get("_positions") or []
        bounds = None
        if positions:
            bounds = {
                "min": [min(float(v[k]) for v in positions) for k in range(3)],
                "max": [max(float(v[k]) for v in positions) for k in range(3)],
            }
        geometries.append({
            "geometry": i, "vertices": g.get("vertex_count"), "triangles": g.get("triangle_count"),
            "skinning": g.get("skinning_descriptor_status"),
            "weight_sum_min": g.get("weight_sum_min"), "weight_sum_max": g.get("weight_sum_max"),
            "bounds": bounds, "vector_stats": g.get("vector_stats"),
        })
    return {
        "model_version": model.get("model_version"), "validated": model.get("validated"),
        "bone_count": model.get("bone_name_count"), "bone_names": model.get("bone_names", []),
        "mesh_count": model.get("mesh_count"), "geometry_count": model.get("geometry_count"),
        "geometries": geometries,
    }

def audit(dt32_cpk: Path, dt32_inventory: Path, dt35_cpk: Path, dt35_inventory: Path,
          output_dir: Path) -> dict[str, Any]:
    inventories = {
        "dt32": json.loads(dt32_inventory.read_text(encoding="utf-8")),
        "dt35": json.loads(dt35_inventory.read_text(encoding="utf-8")),
    }
    cpks = {"dt32": dt32_cpk, "dt35": dt35_cpk}
    output_dir.mkdir(parents=True, exist_ok=True)
    extracted = {}
    with tempfile.TemporaryDirectory(prefix="pes18-sleeve-candidates-") as temp:
        temp = Path(temp)
        for name, (cpk_name, source_path) in CANDIDATES.items():
            payload, meta, wrapper = read_entry_payload(
                cpks[cpk_name], inventories[cpk_name]["header_values"],
                inventories[cpk_name]["directory_entries"], source_path
            )
            decoded = temp / (name + ".model")
            decoded.write_bytes(payload)
            model = inspect_model(
                decoded, include_buffers=True, allow_incomplete_skinning=True,
                allow_nonunit_tangents=True
            )
            extracted[name] = {
                "source_path": source_path, "cpk": cpk_name, "source_bytes": len(payload),
                "source_sha256": sha256(payload), "stored_sha256": meta.get("stored_sha256"),
                "wesys": meta.get("wesys"), "model": model,
                "nonunit_tangent_field_allowed": True,
                "source_tangent_values_preserved": True,
            }
            (output_dir / (name + ".model")).write_bytes(payload)

    arm = extracted["arm_cap"]["model"]
    shirt = extracted["shirt_out"]["model"]
    rows = []
    for name, item in extracted.items():
        model = item["model"]
        arm_x = matrix_crosswalk(arm, model)
        shirt_x = matrix_crosswalk(shirt, model)
        is_sleeve = name.startswith("sleeve_")
        rows.append({
            "name": name, "source_path": item["source_path"], "cpk": item["cpk"],
            "source_bytes": item["source_bytes"], "source_sha256": item["source_sha256"],
            "model": summarize_model(model),
            "crosswalk_to_arm_cap": arm_x, "crosswalk_to_shirt_out": shirt_x,
            **sleeve_bind_compatibility(name, model.get("validated") is True, arm_x, shirt_x),
            "uniform_config_short_sleeve_id1": name == "sleeve_short_cap_001",
        })
    return {
        "format": "keeyx-pes18-dt35-sleeve-collar-candidate-audit-v1",
        "status": "SOURCE_GEOMETRY_AND_BIND_CANDIDATE_AUDIT_ONLY",
        "dt32_cpk_sha256": sha256(dt32_cpk.read_bytes()),
        "dt35_cpk_sha256": sha256(dt35_cpk.read_bytes()),
        "candidates": rows,
        "production_gates": {
            "sleeve_kit_assignment_verified": False, "sleeve_material_mapping_verified": False,
            "sleeve_runtime_skinning_verified": False, "collar_runtime_skinning_verified": False,
            "full_shoulder_seam_render_verified": False, "club_kit_mapping_verified": False,
            "production_player_assignment_approved": False,
        },
        "limitations": [
            "DT32 uniform_config.xml explicitly maps short_sleeve id=1 to sleeve_short_cap_001.model; the DT35 cross-CPK candidate is a bind-compatible source candidate, but player-specific sleeve selection and retail material mapping remain unverified.",
            "Inverse-bind similarity does not prove attachment, material mapping or runtime renderer semantics.",
            "Non-unit tangent field 16 is retained byte-for-byte for candidates; it is not used as a render normal. Normal field 3 remains strict.",
            "No source data is rewritten and no transforms or weights are synthesized.",
            "This is a source audit only, not Android Filament validation.",
        ],
    }

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--dt32-cpk", required=True, type=Path)
    p.add_argument("--dt32-inventory", required=True, type=Path)
    p.add_argument("--dt35-cpk", required=True, type=Path)
    p.add_argument("--dt35-inventory", required=True, type=Path)
    p.add_argument("--output-dir", required=True, type=Path)
    p.add_argument("--output-json", required=True, type=Path)
    a = p.parse_args()
    result = audit(a.dt32_cpk, a.dt32_inventory, a.dt35_cpk, a.dt35_inventory, a.output_dir)
    a.output_json.parent.mkdir(parents=True, exist_ok=True)
    a.output_json.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps([{
        "name": r["name"], "sha256": r["source_sha256"],
        "vertices": sum(g.get("vertices") or 0 for g in r["model"]["geometries"]),
        "triangles": sum(g.get("triangles") or 0 for g in r["model"]["geometries"]),
        "shared_bones": r["crosswalk_to_arm_cap"]["common_bone_count"],
        "max_bind_delta": r["crosswalk_to_arm_cap"]["max_common_inverse_bind_abs_delta"],
        "bind_compatible_candidate": r["bind_compatible_candidate"],
    } for r in result["candidates"]], indent=2))

if __name__ == "__main__":
    main()
