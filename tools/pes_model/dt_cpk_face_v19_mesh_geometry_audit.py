#!/usr/bin/env python3
"""Read-only FACE v19 mesh -> geometry -> vertex/index/material audit."""
from __future__ import annotations
import argparse, hashlib, json, math, struct, zlib
from pathlib import Path

ARRAY = struct.Struct(">3I")
MESH = struct.Struct(">6I")
GEOMETRY = struct.Struct(">5I")
FIELD = struct.Struct(">5I")
FACE = struct.Struct(">6I")
FORMAT_BYTES = {1: 2, 2: 4, 3: 4, 4: 8, 5: 12, 6: 16, 8: 4, 9: 4}
FORMAT_NAMES = {1: "uint16", 2: "uint32", 3: "float32", 4: "doubleFloat32", 5: "tripleFloat32", 6: "quadFloat32", 8: "quadInt8", 9: "quadFloat8"}
DATUM_NAMES = {2: "position", 3: "normal", 4: "color", 7: "uv0", 8: "uv1", 9: "uv2", 10: "uv3", 15: "tangent", 16: "bitangent", 17: "boneWeights", 18: "boneIndices"}
FLOAT_FORMATS = {3, 4, 5, 6}


def decode_wesys(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        raise ValueError("not a byte-zero 16-byte WESYS wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    expected_size = int.from_bytes(raw[12:16], "big")
    if compressed_size != len(raw) - 16:
        raise ValueError("WESYS compressed-size mismatch")
    if expected_size <= 0 or expected_size > 64 * 1024 * 1024:
        raise ValueError("WESYS declared output exceeds the 64 MiB audit bound")
    dec = zlib.decompressobj()
    payload = dec.decompress(raw[16:], expected_size + 1)
    if len(payload) > expected_size or dec.unconsumed_tail:
        raise ValueError("WESYS output exceeds declared decoded size")
    payload += dec.flush(expected_size + 1 - len(payload))
    if len(payload) > expected_size:
        raise ValueError("WESYS output exceeds declared decoded size")
    if not dec.eof or dec.unused_data or dec.unconsumed_tail:
        raise ValueError("WESYS zlib stream is not strictly complete")
    if len(payload) != expected_size:
        raise ValueError("WESYS decoded-size mismatch")
    if payload[:5] != b"MODEL":
        raise ValueError("decoded payload is not MODEL")
    return payload


def bounds(data: bytes, start: int, length: int, label: str) -> tuple[int, int]:
    if start < 0 or length < 0 or start > len(data) or length > len(data) - start:
        raise ValueError(f"{label} outside decoded payload: 0x{start:X}+0x{length:X}")
    return start, start + length


def array(data: bytes, start: int, width: int | None, label: str,
          count_expected: int | None = None, header_expected: int = 12):
    bounds(data, start, 12, label + " header")
    offset, count, record_width = ARRAY.unpack_from(data, start)
    if offset != header_expected:
        raise ValueError(f"{label} header-size mismatch: {offset}")
    if width is not None and record_width != width:
        raise ValueError(f"{label} record-width mismatch: {record_width}")
    if count_expected is not None and count != count_expected:
        raise ValueError(f"{label} record-count mismatch: {count}")
    if offset < 12:
        raise ValueError(f"{label} invalid record start")
    records = start + offset
    bounds(data, records, count * record_width, label + " records")
    return records, count, record_width


def inspect_payload(payload: bytes, source: str = "") -> dict:
    if len(payload) < 0x18 or payload[:5] != b"MODEL":
        raise ValueError("payload is truncated or missing MODEL magic")
    version = int.from_bytes(payload[12:16], "big")
    if version != 19:
        raise ValueError(f"unsupported MODEL version: {version}")
    root_base = int.from_bytes(payload[8:12], "big") + 8
    root_records, root_count, _ = array(payload, root_base, 4, "root section directory", 11)
    section_bases = [root_base + struct.unpack_from(">I", payload, root_records + i * 4)[0]
                     for i in range(root_count)]
    geometry_base, mesh_base, material_base = section_bases[1], section_bases[4], section_bases[6]
    geometry_records, geometry_count, geometry_width = array(payload, geometry_base, 20, "geometry array", 4)
    mesh_records, mesh_count, mesh_width = array(payload, mesh_base, 24, "mesh array", 4)
    material_records, material_count, material_width = array(payload, material_base, 4, "material array", 4)

    materials, material_addresses = [], []
    for i in range(material_count):
        address = material_records + i * material_width
        relative = struct.unpack_from(">I", payload, address)[0]
        start = material_base + relative
        bounds(payload, start, 1, f"material {i} string")
        end = payload.find(b"\0", start)
        if end < 0:
            raise ValueError(f"material {i} string is unterminated")
        name = payload[start:end].decode("ascii")
        if not name or not name.isprintable():
            raise ValueError(f"material {i} string is not printable")
        materials.append(name)
        material_addresses.append(address)

    mesh_results, all_ranges, geometry_seen = [], [], set()
    for i in range(mesh_count):
        mesh_address = mesh_records + i * mesh_width
        rel_geometry, bone_group, annotations, rel_material, rel_section10, unknown_data = MESH.unpack_from(payload, mesh_address)
        rel_geometry = rel_geometry - (1 << 32) if rel_geometry & 0x80000000 else rel_geometry
        rel_material = rel_material - (1 << 32) if rel_material & 0x80000000 else rel_material
        geometry_address = mesh_base + rel_geometry
        material_address = mesh_base + rel_material
        expected_geometry = geometry_records + i * geometry_width
        if geometry_address != expected_geometry or geometry_address in geometry_seen:
            raise ValueError(f"mesh {i} geometry pointer does not resolve uniquely to its geometry record")
        geometry_seen.add(geometry_address)
        if material_address not in material_addresses:
            raise ValueError(f"mesh {i} material pointer does not resolve to section-6 material record")
        material_slot = material_addresses.index(material_address)

        marker, vertex_set_offset, face_offset, unknown2, misc_offset = GEOMETRY.unpack_from(payload, geometry_address)
        if marker != 1 or unknown2 != 0:
            raise ValueError(f"mesh {i} geometry record invariant mismatch")
        vertex_set_address = geometry_base + vertex_set_offset
        vertex_set_records, _, _ = array(payload, vertex_set_address, 4, f"mesh {i} vertex-set array", 1)
        fields_offset = struct.unpack_from(">I", payload, vertex_set_records)[0]
        fields_address = geometry_base + fields_offset
        field_records, field_count, field_width = array(payload, fields_address, 20, f"mesh {i} vertex-field array", header_expected=20)
        bounds(payload, fields_address + 12, 8, f"mesh {i} vertex-field extension header")

        fields, mesh_ranges, vertex_count, position_count = [], [], None, 0
        for j in range(field_count):
            address = field_records + j * field_width
            field_offset, datum_type, datum_format, count, unknown5 = FIELD.unpack_from(payload, address)
            if datum_type not in DATUM_NAMES or datum_format not in FORMAT_BYTES:
                raise ValueError(f"mesh {i} unsupported datum/format {datum_type}/{datum_format}")
            if vertex_count is None:
                vertex_count = count
            elif count != vertex_count:
                raise ValueError(f"mesh {i} conflicting attribute vertex counts")
            if datum_type == 2:
                position_count += 1
                if datum_format != 5:
                    raise ValueError(f"mesh {i} position is not tripleFloat32")
            allowed = {3: (5,), 4: (9,), 7: (4,), 8: (4,), 9: (4,), 10: (4,),
                       15: (5,), 16: (5,), 17: (4, 5, 6), 18: (8,)}
            if datum_type in allowed and datum_format not in allowed[datum_type]:
                raise ValueError(f"mesh {i} {DATUM_NAMES[datum_type]} format mismatch")
            stride = FORMAT_BYTES[datum_format]
            start = geometry_base + field_offset
            _, end = bounds(payload, start, count * stride, f"mesh {i} {DATUM_NAMES[datum_type]} buffer")
            if datum_format in FLOAT_FORMATS:
                components = stride // 4
                fmt = ">" + "f" * components
                for vertex in range(count):
                    values = struct.unpack_from(fmt, payload, start + vertex * stride)
                    if not all(math.isfinite(value) for value in values):
                        raise ValueError(f"mesh {i} {DATUM_NAMES[datum_type]} contains non-finite float")
            fields.append({"datum_type": datum_type, "attribute": DATUM_NAMES[datum_type],
                           "format_id": datum_format, "format": FORMAT_NAMES[datum_format],
                           "vertex_count": count, "stride_bytes": stride,
                           "start": start, "end_exclusive": end, "bytes": end - start})
            mesh_ranges.append((start, end, f"mesh{i}:{DATUM_NAMES[datum_type]}"))
        if not vertex_count or position_count != 1:
            raise ValueError(f"mesh {i} must have exactly one non-empty position stream")

        face_array = geometry_base + face_offset
        face_records, _, _ = array(payload, face_array, 24, f"mesh {i} face descriptor array", 1)
        face_start, unknown6, index_format, index_count, lod_levels, lod_offset = FACE.unpack_from(payload, face_records)
        if unknown6 != 1 or index_format != 1:
            raise ValueError(f"mesh {i} face descriptor marker/index format mismatch")
        if lod_levels != 0:
            raise ValueError(f"mesh {i} LOD face ranges require separate validation")
        if not index_count or index_count % 3:
            raise ValueError(f"mesh {i} index count is empty or not divisible by three")
        index_start = geometry_base + face_start
        _, index_end = bounds(payload, index_start, index_count * 2, f"mesh {i} uint16 index buffer")
        indices = struct.unpack_from(">" + "H" * index_count, payload, index_start)
        index_min, index_max = min(indices), max(indices)
        if index_max >= vertex_count:
            raise ValueError(f"mesh {i} index {index_max} exceeds vertex count {vertex_count}")
        mesh_ranges.append((index_start, index_end, f"mesh{i}:indices-u16"))
        ordered = sorted(mesh_ranges)
        for previous, current in zip(ordered, ordered[1:]):
            if current[0] != previous[1]:
                raise ValueError(f"mesh {i} packed buffer segment has a gap or overlap between {previous[2]} and {current[2]}")
        packed_start, packed_end = ordered[0][0], ordered[-1][1]
        all_ranges.extend(mesh_ranges)
        mesh_results.append({
            "mesh_index": i, "mesh_record_address": mesh_address,
            "geometry_record_address": geometry_address, "geometry_pointer_resolved": True,
            "vertex_count": vertex_count, "vertex_fields": fields,
            "index": {"format": "uint16-big-endian", "stride_bytes": 2,
                      "index_count": index_count, "triangle_count": index_count // 3,
                      "start": index_start, "end_exclusive": index_end, "bytes": index_count * 2,
                      "min_index": index_min, "max_index": index_max,
                      "all_indices_within_vertex_range": True},
            "material": {"slot": material_slot, "name": materials[material_slot],
                         "record_address": material_address, "pointer_resolved": True},
            "packed_buffer_range": {"start": packed_start, "end_exclusive": packed_end,
                                    "bytes": packed_end - packed_start,
                                    "all_attribute_and_index_ranges_contiguous": True},
            "buffer_range_count": len(mesh_ranges),
            "auxiliary_mesh_fields": {"bone_group_offset": bone_group, "annotations_offset": annotations,
                                      "section10_relative": rel_section10, "unknown_data_offset": unknown_data}
        })

    ordered_ranges = sorted(all_ranges)
    for previous, current in zip(ordered_ranges, ordered_ranges[1:]):
        if current[0] < previous[1]:
            raise ValueError(f"overlapping ranges: {previous[2]} and {current[2]}")
    return {
        "format": "keeyx-dt-cpk-face-v19-mesh-geometry-audit-v1",
        "source": source, "model_version": version, "decoded_bytes": len(payload),
        "payload_sha256": hashlib.sha256(payload).hexdigest(),
        "section_bases": {"geometry": geometry_base, "mesh": mesh_base, "materials": material_base},
        "mesh_count": mesh_count, "materials": materials, "meshes": mesh_results,
        "summary": {"vertex_total": sum(x["vertex_count"] for x in mesh_results),
                    "triangle_total": sum(x["index"]["triangle_count"] for x in mesh_results),
                    "buffer_ranges_checked": len(all_ranges), "buffer_ranges_non_overlapping": True,
                    "all_buffer_ranges_in_bounds": True, "mesh_geometry_mapping_proven": True,
                    "mesh_material_mapping_proven": True, "vertex_index_relationship_proven": True,
                    "glb_export_authorized": False}
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("model_root", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    rows, errors = [], []
    for path in sorted(args.model_root.rglob("face_high_x360.model")):
        try:
            rows.append(inspect_payload(decode_wesys(path.read_bytes()), path.as_posix()))
        except Exception as exc:
            errors.append({"source": path.as_posix(), "error": str(exc)})
    report = {"tool": "DT CPK FACE v19 mesh/geometry/vertex/index/material audit",
              "scope": "strict complete WESYS only; read-only; no GLB export",
              "model_file_count": len(rows) + len(errors), "strictly_audited_count": len(rows),
              "rejected_count": len(errors), "models": rows, "errors": errors}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"model_file_count": report["model_file_count"],
                      "strictly_audited_count": report["strictly_audited_count"],
                      "rejected_count": report["rejected_count"],
                      "models": [{"source": x["source"], **x["summary"]} for x in rows]}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
