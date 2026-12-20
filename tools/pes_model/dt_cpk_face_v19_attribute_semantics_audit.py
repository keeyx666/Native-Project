#!/usr/bin/env python3
"""Read-only FACE v19 position/normal/tangent/UV numerical sanity audit."""
from __future__ import annotations
import argparse, json, math, struct
from pathlib import Path
from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys, inspect_payload


def vec3_stats(raw: bytes, count: int) -> dict:
    if len(raw) != count * 12:
        raise ValueError("vec3 buffer byte length mismatch")
    values = [struct.unpack_from(">3f", raw, i * 12) for i in range(count)]
    if not all(math.isfinite(x) for row in values for x in row):
        raise ValueError("vec3 buffer contains non-finite values")
    mins = [min(row[k] for row in values) for k in range(3)]
    maxs = [max(row[k] for row in values) for k in range(3)]
    norms = [math.sqrt(sum(x*x for x in row)) for row in values]
    return {"count": count, "component_min": mins, "component_max": maxs,
            "vector_length_min": min(norms), "vector_length_max": max(norms),
            "max_abs_unit_length_error": max(abs(x - 1.0) for x in norms)}


def uv2_stats(raw: bytes, count: int) -> dict:
    if len(raw) != count * 8:
        raise ValueError("uv2 buffer byte length mismatch")
    values = [struct.unpack_from(">2f", raw, i * 8) for i in range(count)]
    if not all(math.isfinite(x) for row in values for x in row):
        raise ValueError("UV buffer contains non-finite values")
    return {"count": count, "u_min": min(x[0] for x in values),
            "u_max": max(x[0] for x in values), "v_min": min(x[1] for x in values),
            "v_max": max(x[1] for x in values),
            "outside_unit_square_count": sum(not (0.0 <= u <= 1.0 and 0.0 <= v <= 1.0)
                                              for u, v in values)}


def inspect_attributes(payload: bytes, geometry: dict) -> dict:
    results = []
    for mesh in geometry["meshes"]:
        fields = {x["attribute"]: x for x in mesh["vertex_fields"]}
        count = mesh["vertex_count"]
        def raw(name):
            field = fields[name]
            return payload[field["start"]:field["end_exclusive"]]
        row = {"mesh_index": mesh["mesh_index"], "vertex_count": count}
        row["position"] = vec3_stats(raw("position"), count)
        for name in ("normal", "tangent", "bitangent"):
            if name in fields:
                row[name] = vec3_stats(raw(name), count)
        if "uv0" in fields:
            row["uv0"] = uv2_stats(raw("uv0"), count)
        if all(name in fields for name in ("normal", "tangent", "bitangent")):
            max_dot = 0.0
            for i in range(count):
                normal = struct.unpack_from(">3f", raw("normal"), i * 12)
                tangent = struct.unpack_from(">3f", raw("tangent"), i * 12)
                bitangent = struct.unpack_from(">3f", raw("bitangent"), i * 12)
                max_dot = max(max_dot, abs(sum(a*b for a,b in zip(normal,tangent))),
                              abs(sum(a*b for a,b in zip(normal,bitangent))),
                              abs(sum(a*b for a,b in zip(tangent,bitangent))))
            row["max_abs_normal_tangent_bitangent_pair_dot"] = max_dot
            if max_dot > 2e-4:
                raise ValueError(f"mesh {mesh['mesh_index']} basis vectors are not sufficiently orthogonal")
            for name in ("normal", "tangent", "bitangent"):
                if row[name]["max_abs_unit_length_error"] > 1e-4:
                    raise ValueError(f"mesh {mesh['mesh_index']} {name} vectors fail unit-length tolerance")
        results.append(row)
    return {"meshes": results,
            "summary": {"unit_normal_tangent_bitangent_checks_pass": True,
                        "finite_position_and_uv_checks_pass": True,
                        "uv_values_preserved_without_clamping": True,
                        "glb_export_authorized": False}}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("model_root", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    rows, errors = [], []
    for path in sorted(args.model_root.rglob("face_high_x360.model")):
        try:
            payload = decode_wesys(path.read_bytes())
            geometry = inspect_payload(payload, path.as_posix())
            rows.append({"source": path.as_posix(), "payload_sha256": geometry["payload_sha256"],
                         **inspect_attributes(payload, geometry)})
        except Exception as exc:
            errors.append({"source": path.as_posix(), "error": str(exc)})
    report = {"tool": "DT CPK FACE v19 attribute numerical sanity audit",
              "strictly_audited_count": len(rows), "rejected_count": len(errors),
              "models": rows, "errors": errors}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"strictly_audited_count": len(rows), "rejected_count": len(errors),
                      "models": [{"source": x["source"], "summary": x["summary"],
                                  "meshes": [{"mesh": m["mesh_index"],
                                              "position_bounds": [m["position"]["component_min"],m["position"]["component_max"]],
                                              "normal_unit_error": m.get("normal",{}).get("max_abs_unit_length_error"),
                                              "tangent_unit_error": m.get("tangent",{}).get("max_abs_unit_length_error"),
                                              "bitangent_unit_error": m.get("bitangent",{}).get("max_abs_unit_length_error"),
                                              "max_basis_dot": m.get("max_abs_normal_tangent_bitangent_pair_dot"),
                                              "uv0_bounds": [m["uv0"]["u_min"],m["uv0"]["u_max"],m["uv0"]["v_min"],m["uv0"]["v_max"]]}
                                             for m in x["meshes"]]} for x in rows]}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
