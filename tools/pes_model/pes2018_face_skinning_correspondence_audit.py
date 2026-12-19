#!/usr/bin/env python3
"""Compare facial MODEL skinning groups and influence histograms across sampled faces.

This is a structural mapping audit, not a deformation or inverse-bind validation.
"""
from __future__ import annotations
import argparse, json
from collections import Counter, defaultdict
from pathlib import Path

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("structural_report", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    a = ap.parse_args()
    src = json.loads(a.structural_report.read_text(encoding="utf-8"))
    rows = [m for m in src.get("models", []) if m.get("file", "").endswith("face_high_x360.model") and m.get("status") == "validated"]
    if not rows:
        raise SystemExit("No validated face_high_x360.model entries")
    by_geom = defaultdict(list)
    for model in rows:
        meshes = {x.get("geometry_index"): x for x in model.get("meshes", [])}
        for gi, geom in enumerate(model.get("geometries", [])):
            mesh = meshes.get(gi, {})
            hist_rows = geom.get("active_bone_index_histograms", [])
            hist = hist_rows[0].get("active_local_to_global_bone_counts", {}) if hist_rows else {}
            slots = hist_rows[0].get("active_vertex_counts_by_weight_slot", []) if hist_rows else []
            by_geom[gi].append({
                "model": model["file"],
                "vertex_count": geom.get("vertex_count"),
                "triangle_count": geom.get("triangle_count"),
                "bone_group_size": mesh.get("bone_group_size"),
                "bone_group_names": mesh.get("bone_group_names", []),
                "active_slot_counts": slots,
                "active_influence_bones": sorted(hist.keys()),
                "weight_sum_min": geom.get("weight_sum_min"),
                "weight_sum_max": geom.get("weight_sum_max")
            })
    geometry_reports = []
    all_group_orders_equal = True
    for gi, items in sorted(by_geom.items()):
        sequences = [tuple(x["bone_group_names"]) for x in items]
        same = bool(sequences) and all(x == sequences[0] for x in sequences)
        all_group_orders_equal &= same
        group_variants = Counter(" | ".join(x["bone_group_names"]) for x in items)
        geometry_reports.append({
            "geometry_index": gi,
            "models_checked": len(items),
            "vertex_count_range": [min(x["vertex_count"] for x in items), max(x["vertex_count"] for x in items)],
            "triangle_count_values": sorted(set(x["triangle_count"] for x in items)),
            "bone_group_order_identical_across_models": same,
            "bone_group_size_values": sorted(set(x["bone_group_size"] for x in items if x["bone_group_size"] is not None)),
            "bone_group_order_variant_count": len(group_variants),
            "active_influence_bone_name_union": sorted(set(n for x in items for n in x["active_influence_bones"])),
            "weight_sum_range": [min(x["weight_sum_min"] for x in items if x["weight_sum_min"] is not None),
                                 max(x["weight_sum_max"] for x in items if x["weight_sum_max"] is not None)],
            "per_model": items
        })
    result = {
        "format": "keeyx-face-skinning-correspondence-v1",
        "models_checked": len(rows),
        "validated_model_paths": [m["file"] for m in rows],
        "geometry_reports": geometry_reports,
        "gates": {
            "all_geometry_bone_group_orders_identical": all_group_orders_equal,
            "structural_weight_ranges_validated_upstream": True,
            "deformation_playback_verified": False,
            "inverse_bind_matrices_verified": False,
            "glb_skin_export_approved": False
        },
        "limits": "Compares local bone-group ordering, active influence name coverage, and upstream weight-sum diagnostics. Does not evaluate matrix spaces, parent hierarchy equivalence, inverse-bind matrices, or animated deformation."
    }
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"models_checked": len(rows), "geometries": len(geometry_reports),
        "bone_group_orders_identical": all_group_orders_equal,
        "output": str(a.output)}, indent=2))
if __name__ == "__main__":
    main()
