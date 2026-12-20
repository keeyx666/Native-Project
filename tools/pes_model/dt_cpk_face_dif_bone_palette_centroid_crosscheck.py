#!/usr/bin/env python3
"""Read-only FACE DIF vs face-mesh bone-weighted-centroid crosscheck."""
from __future__ import annotations
import argparse, base64, hashlib, json, math, struct, zlib
from pathlib import Path
import xml.etree.ElementTree as ET


def decode_wesys(raw: bytes, model: bool = False) -> bytes:
    signature = raw[3:8] if model else raw[4:8]
    if len(raw) < 16:
        raise ValueError("invalid WESYS wrapper")
    if model and signature != b"WESYS":
        raise ValueError("invalid WESYS model wrapper")
    if not model and signature != b"ESYS":
        raise ValueError("invalid WESYS XML wrapper")
    compressed = int.from_bytes(raw[8:12], "big")
    expected = int.from_bytes(raw[12:16], "big")
    if compressed != len(raw) - 16:
        raise ValueError("WESYS compressed-size mismatch")
    dec = zlib.decompressobj()
    payload = dec.decompress(raw[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail:
        raise ValueError("WESYS stream is incomplete")
    if len(payload) != expected:
        raise ValueError("WESYS decoded-size mismatch")
    return payload


def read_array(data: bytes, start: int, width: int | None = None,
               count: int | None = None) -> tuple[int, int, int]:
    offset, actual_count, actual_width = struct.unpack_from(">3I", data, start)
    if offset < 12 or (width is not None and actual_width != width):
        raise ValueError("array header mismatch")
    if count is not None and actual_count != count:
        raise ValueError("array count mismatch")
    begin = start + offset
    if begin + actual_count * actual_width > len(data):
        raise ValueError("array outside model payload")
    return begin, actual_count, actual_width


def pearson(a: list[float], b: list[float]) -> float | None:
    if len(a) != len(b) or not a:
        raise ValueError("correlation vectors must have equal nonzero lengths")
    ma, mb = sum(a) / len(a), sum(b) / len(b)
    va = sum((x - ma) ** 2 for x in a)
    vb = sum((y - mb) ** 2 for y in b)
    if not va or not vb:
        return None
    return sum((x - ma) * (y - mb) for x, y in zip(a, b)) / math.sqrt(va * vb)


def rms(a: list[tuple[float, float, float]],
        b: list[tuple[float, float, float]]) -> float:
    if len(a) != len(b) or not a:
        raise ValueError("RMS vectors must have equal nonzero lengths")
    return math.sqrt(sum((x - y) ** 2 for av, bv in zip(a, b)
                         for x, y in zip(av, bv)) / (len(a) * 3))


def inspect_pair(folder: Path) -> dict:
    xml_bytes = decode_wesys((folder / "face.xml").read_bytes())
    root = ET.fromstring(xml_bytes)
    node = next((x for x in root.iter()
                 if x.tag.split("}")[-1].lower() == "dif"), None)
    if node is None:
        raise ValueError("missing DIF element")
    dif = base64.b64decode("".join((node.text or "").split()), validate=True)
    if len(dif) != 960 or dif[:4] != b"FACE" or int.from_bytes(dif[4:8], "big") != 5:
        raise ValueError("unexpected FACE DIF v5 header")
    vectors = []
    for i in range(33):
        off = 240 + i * 16
        values = struct.unpack_from(">3f", dif, off)
        tail = int.from_bytes(dif[off + 12:off + 16], "big")
        if not all(math.isfinite(x) for x in values) or tail != 0:
            raise ValueError("invalid DIF triplet record")
        vectors.append(values)

    raw = (folder / "face_high_x360.model").read_bytes()
    model = decode_wesys(raw, model=True)
    if model[:5] != b"MODEL" or int.from_bytes(model[12:16], "big") != 19:
        raise ValueError("not MODEL v19")
    root_base = int.from_bytes(model[8:12], "big") + 8
    root_records, root_count, _ = read_array(model, root_base, 4, 11)
    sections = [root_base + struct.unpack_from(">I", model, root_records + i * 4)[0]
                for i in range(root_count)]

    # Ordered bone-name table.
    name_base = sections[5]
    name_records, name_count, _ = read_array(model, name_base, 4, 40)
    names = []
    for i in range(name_count):
        start = name_base + struct.unpack_from(">I", model, name_records + i * 4)[0]
        end = model.find(b"\0", start)
        if end < 0:
            raise ValueError("unterminated bone name")
        names.append(model[start:end].decode("ascii"))

    # Section-0 transform table, retaining its fourth-column values as raw data.
    s0 = sections[0]
    s0_records, _, _ = read_array(model, s0, 4, 5)
    matrix_array = s0 + struct.unpack_from(">I", model, s0_records)[0]
    matrix_records, matrix_count, _ = read_array(model, matrix_array, 12, 40)
    matrices = []
    for i in range(matrix_count):
        relative, entry_type, count = struct.unpack_from(">3I", model, matrix_records + i * 12)
        if entry_type != 7 or count != 1:
            raise ValueError("unexpected transform record")
        matrix = struct.unpack_from(">12f", model, matrix_array + relative)
        if not all(math.isfinite(x) for x in matrix):
            raise ValueError("non-finite transform")
        matrices.append(matrix)

    # Face mesh 0's 33-entry local-to-global bone group.
    mesh_base = sections[4]
    mesh_records, _, _ = read_array(model, mesh_base, 24, 4)
    group_pointer_offset = struct.unpack_from(">I", model, mesh_records + 4)[0]
    pointer_array = mesh_base + group_pointer_offset
    pointer_records, _, _ = read_array(model, pointer_array, 4, 1)
    group_relative = struct.unpack_from(">i", model, pointer_records)[0]
    group_base = mesh_base + group_relative
    if struct.unpack_from(">3I", model, group_base) != (16, 1, 12):
        raise ValueError("unexpected face bone-group array")
    extension = struct.unpack_from(">I", model, group_base + 12)[0]
    entry_offset, entry_type, group_size = struct.unpack_from(">3I", model, group_base + 16)
    if extension != 2 or entry_type != 1 or group_size != 33:
        raise ValueError("face bone-group is not 33 entries")
    global_ids = struct.unpack_from(">" + "H" * group_size, model, group_base + entry_offset)
    if max(global_ids) >= len(names):
        raise ValueError("bone group references unknown global ID")

    # Face mesh 0 position, weights and local influence indices.
    geometry_base = sections[1]
    geometry_records, _, _ = read_array(model, geometry_base, 20, 4)
    _, vertex_set_offset, _, _, _ = struct.unpack_from(">5I", model, geometry_records)
    vertex_set = geometry_base + vertex_set_offset
    vertex_set_records, _, _ = read_array(model, vertex_set, 4, 1)
    field_array = geometry_base + struct.unpack_from(">I", model, vertex_set_records)[0]
    field_records, field_count, field_width = read_array(model, field_array, 20)
    fields = {}
    for i in range(field_count):
        offset, datum, fmt, count, _ = struct.unpack_from(">5I", model, field_records + i * field_width)
        if datum in (2, 17, 18):
            fields[datum] = (geometry_base + offset, fmt, count)
    if set(fields) != {2, 17, 18}:
        raise ValueError("face mesh position/weight/index fields missing")
    pos_off, pos_fmt, vertex_count = fields[2]
    weight_off, weight_fmt, weight_count = fields[17]
    index_off, index_fmt, index_count = fields[18]
    if (pos_fmt, weight_fmt, index_fmt) != (5, 6, 8) or weight_count != vertex_count or index_count != vertex_count:
        raise ValueError("unexpected face mesh attribute formats/counts")
    positions = [struct.unpack_from(">3f", model, pos_off + i * 12) for i in range(vertex_count)]
    weights = [struct.unpack_from(">4f", model, weight_off + i * 16) for i in range(vertex_count)]
    indices = [struct.unpack_from(">4B", model, index_off + i * 4) for i in range(vertex_count)]

    centroids = []
    for local in range(group_size):
        total, sums = 0.0, [0.0, 0.0, 0.0]
        for point, lanes, local_ids in zip(positions, weights, indices):
            weight = sum(lanes[k] for k in range(4) if local_ids[k] == local)
            if any(not math.isfinite(x) or x < 0 for x in lanes) or abs(sum(lanes) - 1.0) > 1e-4:
                raise ValueError("invalid face mesh skin weights")
            if any(lanes[k] > 0 and local_ids[k] >= group_size for k in range(4)):
                raise ValueError("active local influence index outside group")
            total += weight
            for axis in range(3):
                sums[axis] += point[axis] * weight
        if total <= 0:
            raise ValueError("palette entry has no weighted vertices")
        centroids.append(tuple(x / total for x in sums))

    return {
        "player": folder.name,
        "dif": vectors,
        "centroids": centroids,
        "matrix_translation": [(matrices[gid][3], matrices[gid][7], matrices[gid][11])
                               for gid in global_ids],
        "global_ids": list(global_ids),
        "bone_names": [names[gid] for gid in global_ids],
        "model_sha256": hashlib.sha256(model).hexdigest(),
        "dif_sha256": hashlib.sha256(dif).hexdigest(),
        "vertex_count": vertex_count,
    }


def build_report(root: Path) -> dict:
    accepted, rejected = [], []
    for xml in sorted(root.rglob("face.xml")):
        try:
            accepted.append(inspect_pair(xml.parent))
        except Exception as exc:
            rejected.append({"folder": str(xml.parent), "reason": str(exc)})
    if len(accepted) < 2:
        raise ValueError("fewer than two complete paired FACE samples")
    first, second = accepted[0], accepted[1]
    if first["global_ids"] != second["global_ids"] or first["bone_names"] != second["bone_names"]:
        raise ValueError("face bone-palette order differs; paired comparison withheld")

    by_axis = []
    flat_dif, flat_centroid, flat_matrix = [], [], []
    for axis in range(3):
        dif_delta = [second["dif"][i][axis] - first["dif"][i][axis] for i in range(33)]
        centroid_delta = [second["centroids"][i][axis] - first["centroids"][i][axis] for i in range(33)]
        matrix_delta = [second["matrix_translation"][i][axis] - first["matrix_translation"][i][axis]
                        for i in range(33)]
        by_axis.append({
            "component_index": axis,
            "dif_vs_centroid_delta_pearson": pearson(dif_delta, centroid_delta),
            "dif_vs_matrix_translation_delta_pearson": pearson(dif_delta, matrix_delta),
            "dif_centroid_delta_rms": math.sqrt(sum((x-y)**2 for x,y in zip(dif_delta, centroid_delta))/33),
            "dif_matrix_translation_delta_rms": math.sqrt(sum((x-y)**2 for x,y in zip(dif_delta, matrix_delta))/33),
        })
        flat_dif.extend(dif_delta)
        flat_centroid.extend(centroid_delta)
        flat_matrix.extend(matrix_delta)

    return {
        "scope": "FACE-only; read-only; no Body Global; no source modifications; no GLB",
        "strictly_paired_samples": len(accepted),
        "rejected_or_incomplete_samples": len(rejected),
        "samples": [{"player": r["player"], "model_sha256": r["model_sha256"],
                     "dif_sha256": r["dif_sha256"], "face_vertices": r["vertex_count"],
                     "face_palette_count": len(r["global_ids"])} for r in accepted],
        "record_count_matches_face_palette": len(first["dif"]) == len(first["global_ids"]) == 33,
        "palette_order": first["bone_names"],
        "direct_same_slot_comparison": {
            "player_1_dif_vs_weighted_centroid_rms": rms(first["dif"], first["centroids"]),
            "player_2_dif_vs_weighted_centroid_rms": rms(second["dif"], second["centroids"]),
            "player_1_dif_vs_matrix_translation_rms": rms(first["dif"], first["matrix_translation"]),
            "player_2_dif_vs_matrix_translation_rms": rms(second["dif"], second["matrix_translation"]),
        },
        "cross_player_delta_comparison": {
            "flattened_dif_vs_centroid_delta_pearson": pearson(flat_dif, flat_centroid),
            "flattened_dif_vs_matrix_translation_delta_pearson": pearson(flat_dif, flat_matrix),
            "by_component": by_axis,
        },
        "interpretation": "The 33-to-33 count/order is only a candidate correspondence. Direct vectors and two-sample deltas do not prove one-to-one bone mapping or deformation semantics.",
        "gate": "DIF semantics NOT PROVEN; production use NOT AUTHORIZED; GLB export BLOCKED",
        "rejected_samples": rejected,
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path, help="root containing extracted CPK player folders")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_report(args.root)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({k: v for k, v in report.items() if k != "rejected_samples"}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
