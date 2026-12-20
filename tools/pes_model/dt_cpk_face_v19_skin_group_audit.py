#!/usr/bin/env python3
"""Read-only FACE v19 bone-group and active skin-influence audit."""
from __future__ import annotations
import argparse, json, math, struct
from pathlib import Path
from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys, inspect_payload


def validate_influences(index_bytes: bytes, weight_bytes: bytes, vertex_count: int,
                        group_size: int, tolerance: float = 1e-4) -> dict:
    if len(index_bytes) != vertex_count * 4 or len(weight_bytes) != vertex_count * 16:
        raise ValueError("skin index/weight byte length mismatch")
    invalid, sums, active_counts, active_local = [], [], [0, 0, 0, 0], {}
    for vertex in range(vertex_count):
        indices = struct.unpack_from(">4B", index_bytes, vertex * 4)
        weights = struct.unpack_from(">4f", weight_bytes, vertex * 16)
        if not all(math.isfinite(w) and w >= -1e-7 for w in weights):
            raise ValueError(f"vertex {vertex} has invalid skin weights")
        total = sum(weights)
        sums.append(total)
        if abs(total - 1.0) > tolerance:
            raise ValueError(f"vertex {vertex} skin weights do not sum to one: {total}")
        for lane, (bone_index, weight) in enumerate(zip(indices, weights)):
            if weight > 0.0:
                active_counts[lane] += 1
                active_local[bone_index] = active_local.get(bone_index, 0) + 1
                if bone_index >= group_size:
                    invalid.append({"vertex": vertex, "lane": lane, "local_index": bone_index,
                                    "weight": weight, "group_size": group_size})
    if invalid:
        raise ValueError(f"active bone indices outside local group: {invalid[:3]}")
    return {"active_influence_lanes": sum(active_counts), "active_lanes_by_slot": active_counts,
            "active_local_index_histogram": dict(sorted(active_local.items())),
            "active_local_index_max": max(active_local, default=0),
            "active_indices_within_group": True, "weight_sum_min": min(sums),
            "weight_sum_max": max(sums), "all_vertex_weight_sums_within_tolerance": True}


def inspect_skinning(payload: bytes, geometry_report: dict) -> dict:
    root_base = int.from_bytes(payload[8:12], "big") + 8
    root_records = root_base + 12
    pointers = [struct.unpack_from(">I", payload, root_records + i * 4)[0] for i in range(11)]
    section0, section5 = root_base + pointers[0], root_base + pointers[5]
    mesh_base = geometry_report["section_bases"]["mesh"]

    name_header = struct.unpack_from(">3I", payload, section5)
    if name_header != (12, 40, 4):
        raise ValueError(f"unexpected section-5 bone-name array header: {name_header}")
    name_records = section5 + name_header[0]
    names = []
    for i in range(name_header[1]):
        relative = struct.unpack_from(">I", payload, name_records + i * 4)[0]
        start = section5 + relative
        if start >= len(payload):
            raise ValueError(f"bone name {i} out of bounds")
        end = payload.find(b"\0", start)
        if end < 0:
            raise ValueError(f"bone name {i} is unterminated")
        names.append(payload[start:end].decode("ascii"))
    if len(set(names)) != 40:
        raise ValueError("bone names are not 40 unique names")

    section0_header = struct.unpack_from(">3I", payload, section0)
    if section0_header != (12, 5, 4):
        raise ValueError(f"unexpected section-0 array header: {section0_header}")
    matrix_array = section0 + struct.unpack_from(">I", payload, section0 + 12)[0]
    matrix_header = struct.unpack_from(">3I", payload, matrix_array)
    if matrix_header != (16, 40, 12):
        raise ValueError(f"unexpected bone-transform array header: {matrix_header}")
    matrix_records, matrix_count = matrix_array + 16, 0
    for i in range(40):
        relative, entry_type, count = struct.unpack_from(">3I", payload, matrix_records + i * 12)
        if entry_type != 7 or count != 1:
            raise ValueError(f"bone transform record {i} is not a single type-7 matrix")
        start = matrix_array + relative
        if start > len(payload) - 48:
            raise ValueError(f"bone transform matrix {i} out of bounds")
        values = struct.unpack_from(">12f", payload, start)
        if not all(math.isfinite(v) for v in values):
            raise ValueError(f"bone transform matrix {i} contains non-finite values")
        matrix_count += 1
    if matrix_count != len(names):
        raise ValueError("bone name and transform matrix counts differ")

    results = []
    for mesh in geometry_report["meshes"]:
        i, mesh_record = mesh["mesh_index"], mesh["mesh_record_address"]
        _, group_pointer_offset, _, _, _, _ = struct.unpack_from(">6I", payload, mesh_record)
        pointer_array = mesh_base + group_pointer_offset
        pointer_header = struct.unpack_from(">3I", payload, pointer_array)
        if pointer_header != (12, 1, 4):
            raise ValueError(f"mesh {i} bone-group pointer array mismatch: {pointer_header}")
        relative_group = struct.unpack_from(">i", payload, pointer_array + 12)[0]
        group_base = mesh_base + relative_group
        group_header = struct.unpack_from(">3I", payload, group_base)
        if group_header != (16, 1, 12):
            raise ValueError(f"mesh {i} bone-group data array mismatch: {group_header}")
        extension = struct.unpack_from(">I", payload, group_base + 12)[0]
        entry_offset, entry_type, group_size = struct.unpack_from(">3I", payload, group_base + 16)
        if extension != 2 or entry_type != 1 or not group_size:
            raise ValueError(f"mesh {i} bone-group record invariant mismatch")
        ids_start = group_base + entry_offset
        if ids_start > len(payload) - group_size * 2:
            raise ValueError(f"mesh {i} bone-group IDs out of bounds")
        global_ids = struct.unpack_from(">" + "H" * group_size, payload, ids_start)
        if max(global_ids) >= len(names):
            raise ValueError(f"mesh {i} bone group references unknown global bone")
        fields = {field["datum_type"]: field for field in mesh["vertex_fields"]}
        if 18 not in fields or 17 not in fields:
            raise ValueError(f"mesh {i} lacks bone-index or bone-weight attribute")
        index_field, weight_field = fields[18], fields[17]
        influence = validate_influences(
            payload[index_field["start"]:index_field["end_exclusive"]],
            payload[weight_field["start"]:weight_field["end_exclusive"]],
            mesh["vertex_count"], group_size)
        results.append({"mesh_index": i, "bone_group_size": group_size,
                        "global_bone_ids": list(global_ids),
                        "bone_names_in_group_order": [names[x] for x in global_ids],
                        "vertex_count": mesh["vertex_count"], "influences": influence})
    return {"bone_name_count": len(names), "bone_transform_matrix_count": matrix_count,
            "meshes": results,
            "summary": {"all_global_bone_ids_resolve": True,
                        "all_active_local_indices_within_group": True,
                        "all_vertex_weight_sums_within_1e-4_of_one": True,
                        "glb_skin_export_authorized": False}}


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
                         **inspect_skinning(payload, geometry)})
        except Exception as exc:
            errors.append({"source": path.as_posix(), "error": str(exc)})
    report = {"tool": "DT CPK FACE v19 bone group and influence audit",
              "strictly_audited_count": len(rows), "rejected_count": len(errors),
              "models": rows, "errors": errors}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"strictly_audited_count": len(rows), "rejected_count": len(errors),
                      "models": [{"source": x["source"], "summary": x["summary"],
                                  "groups": [{"mesh": m["mesh_index"], "group_size": m["bone_group_size"],
                                              "active_index_max": m["influences"]["active_local_index_max"],
                                              "active_lanes": m["influences"]["active_influence_lanes"],
                                              "weight_sum_min": m["influences"]["weight_sum_min"],
                                              "weight_sum_max": m["influences"]["weight_sum_max"]}
                                             for m in x["meshes"]]} for x in rows]}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
