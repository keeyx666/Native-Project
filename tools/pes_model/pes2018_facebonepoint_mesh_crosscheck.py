#!/usr/bin/env python3
"""Cross-check facebonepoint opaque arrays against facial.model geometry counts.

This is a structural correlation only. It does not assign semantic meaning to
any facebonepoint field and never authorizes rig/GLB export.
"""
from __future__ import annotations
import argparse, json, math, struct
from pathlib import Path


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("facebonepoint", type=Path)
    ap.add_argument("model_report", type=Path)
    ap.add_argument("--output", type=Path, default=Path("facebonepoint-mesh-crosscheck.json"))
    a = ap.parse_args()
    raw = a.facebonepoint.read_bytes()
    if len(raw) < 12:
        raise ValueError("facebonepoint file shorter than header")
    magic, count, stride = struct.unpack_from(">3I", raw, 0)
    if stride != 24 or 12 + count * stride > len(raw):
        raise ValueError("unexpected record table bounds")
    records = []
    for i in range(count):
        vals = struct.unpack_from(">6I", raw, 12 + i * stride)
        name_off = vals[1]
        end = raw.find(bytes([0]), name_off)
        if name_off >= len(raw) or end < 0:
            raise ValueError(f"invalid name offset at record {i}")
        name = raw[name_off:end].decode("ascii")
        records.append({"index": i, "field_0": vals[0], "name": name,
                        "offsets": [vals[2], vals[3], vals[5]], "reserved": vals[4]})
    model_report = json.loads(a.model_report.read_text(encoding="utf-8"))
    model = next((m for m in model_report.get("models", []) if m.get("file") == "facial.model"), None)
    if model is None:
        raise ValueError("facial.model entry missing from model structarray report")
    geometries = model.get("geometries", [])
    mesh_counts = [g.get("vertex_count") for g in geometries]
    arrays = []
    for r in records:
        if r["name"] != "sk_head":
            continue
        offsets = r["offsets"]
        # The 1400 value is field_0, not a proven element count. Test 1400 * 4
        # byte spans as a hypothesis and report raw statistics only.
        spans = []
        for j, off in enumerate(offsets):
            size = 1400 * 4
            block = raw[off:off + size] if off <= len(raw) else b""
            row = {"slot": j, "offset": off, "hypothesized_bytes": size,
                   "available_bytes": len(block), "exact_span": len(block) == size}
            if len(block) == size:
                values = struct.unpack(">1400I", block)
                row.update({"u32_min": min(values), "u32_max": max(values),
                            "u32_unique": len(set(values)), "first_16": list(values[:16])})
                floats = struct.unpack(">1400f", block)
                finite = [x for x in floats if math.isfinite(x)]
                row.update({"f32_finite_count": len(finite),
                            "f32_min": min(finite), "f32_max": max(finite),
                            "f32_unique": len(set(floats)), "first_8_f32": list(floats[:8])})
            spans.append(row)
        arrays.append({"record": r, "candidate_blocks": spans})
    index_candidates = [x for x in arrays for x in x["candidate_blocks"] if x.get("exact_span")]
    index_block = next((x for x in index_candidates if x["slot"] == 2), None)
    report = {
        "format": "keeyx-facebonepoint-mesh-crosscheck-v1",
        "header": {"magic": magic, "record_count": count, "record_size": stride},
        "facial_model": {"geometry_count": len(geometries), "vertex_counts": mesh_counts,
                         "bone_name_count": model.get("bone_name_count"),
                         "bone_matrix_count": model.get("bone_matrix_count"),
                         "bone_group_sizes": model.get("bone_group_sizes")},
        "sk_head_candidate_arrays": arrays,
        "correlations": {
            "third_array_max_index_matches_primary_geometry_range": bool(
                index_block and mesh_counts and index_block.get("u32_max") == mesh_counts[0] - 1),
            "third_array_unique_count": index_block.get("u32_unique") if index_block else None,
            "primary_geometry_vertex_count": mesh_counts[0] if mesh_counts else None,
            "field_0_equals_hypothesized_array_length": bool(arrays and arrays[0]["record"]["field_0"] == 1400)
        },
        "limits": "The 1400*4 spans are a tested structural hypothesis. Matching index bounds do not prove array purpose, vertex correspondence, weights, or animation semantics. No rig/GLB export approval."
    }
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps({"output": str(a.output), "geometry_vertex_counts": mesh_counts,
                      "candidate_blocks": len(index_candidates),
                      "index_range_match": report["correlations"]["third_array_max_index_matches_primary_geometry_range"]}, indent=2))


if __name__ == "__main__":
    main()
