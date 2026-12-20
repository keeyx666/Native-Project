#!/usr/bin/env python3
"""Test whether FACE DIF anchor values match same-name weighted mesh centroids."""
from __future__ import annotations
import argparse
import base64
import json
import math
import random
import statistics
import struct
import zlib
from pathlib import Path
import xml.etree.ElementTree as ET

from dt_cpk_face_dif_known_eye_mouth_offset_audit import inspect_dif
from dt_cpk_face_dif_facial_anchor_name_crosscheck import (
    REFERENCE_ORDER,
    decode_wesys_model,
    read_bone_names,
)

def array(data: bytes, start: int, width: int | None = None,
          count: int | None = None) -> tuple[int, int, int]:
    offset, actual_count, actual_width = struct.unpack_from(">3I", data, start)
    if offset < 12 or (width is not None and actual_width != width):
        raise ValueError("array header mismatch")
    if count is not None and actual_count != count:
        raise ValueError("array count mismatch")
    records = start + offset
    if records + actual_count * actual_width > len(data):
        raise ValueError("array outside payload")
    return records, actual_count, actual_width


def pearson(a: list[float], b: list[float]) -> float | None:
    if len(a) != len(b) or not a:
        raise ValueError("correlation arrays must have equal nonzero length")
    ma, mb = sum(a) / len(a), sum(b) / len(b)
    va = sum((x - ma) ** 2 for x in a)
    vb = sum((y - mb) ** 2 for y in b)
    if not va or not vb:
        return None
    return sum((x - ma) * (y - mb) for x, y in zip(a, b)) / math.sqrt(va * vb)


def fit_translation_rms(source: list[tuple[float, float, float]],
                        target: list[tuple[float, float, float]]) -> tuple[tuple[float, float, float], float]:
    if len(source) != len(target) or not source:
        raise ValueError("translation fit requires equal nonempty point sets")
    offset = tuple(
        sum(target[i][axis] - source[i][axis] for i in range(len(source))) / len(source)
        for axis in range(3)
    )
    residual = math.sqrt(sum(
        (target[i][axis] - source[i][axis] - offset[axis]) ** 2
        for i in range(len(source)) for axis in range(3)
    ) / (len(source) * 3))
    return offset, residual


def permutation_control(source: list[tuple[float, float, float]],
                        target: list[tuple[float, float, float]],
                        seed: int = 1234, iterations: int = 1000) -> dict:
    _, correct = fit_translation_rms(source, target)
    rng = random.Random(seed)
    values = []
    for _ in range(iterations):
        shuffled = target[:]
        rng.shuffle(shuffled)
        _, residual = fit_translation_rms(source, shuffled)
        values.append(residual)
    ordered = sorted(values)
    return {
        "seed": seed,
        "iterations": iterations,
        "correct_name_pairing_translation_residual_rms": correct,
        "random_permutation_median_rms": statistics.median(values),
        "random_permutation_p10_rms": ordered[max(0, int(iterations * 0.10) - 1)],
        "random_permutation_min_rms": ordered[0],
        "random_permutations_at_or_below_correct": sum(value <= correct for value in values),
    }


def parse_model_geometry(payload: bytes) -> tuple[list[str], dict[str, tuple[float, float, float]]]:
    names = read_bone_names(payload)
    root_base = int.from_bytes(payload[8:12], "big") + 8
    root_records, root_count, _ = array(payload, root_base, 4, 11)
    sections = [root_base + struct.unpack_from(">I", payload, root_records + i * 4)[0]
                for i in range(root_count)]
    mesh_base, geometry_base = sections[4], sections[1]

    mesh_records, mesh_count, mesh_width = array(payload, mesh_base, 24, 4)
    mesh0 = mesh_records
    group_pointer_offset = struct.unpack_from(">I", payload, mesh0 + 4)[0]
    pointer_array = mesh_base + group_pointer_offset
    pointer_records, _, _ = array(payload, pointer_array, 4, 1)
    group_relative = struct.unpack_from(">i", payload, pointer_records)[0]
    group_base = mesh_base + group_relative
    if struct.unpack_from(">3I", payload, group_base) != (16, 1, 12):
        raise ValueError("unexpected mesh-0 bone-group header")
    extension = struct.unpack_from(">I", payload, group_base + 12)[0]
    entry_offset, entry_type, group_size = struct.unpack_from(">3I", payload, group_base + 16)
    if extension != 2 or entry_type != 1 or group_size != 33:
        raise ValueError("unexpected mesh-0 bone-group record")
    ids_start = group_base + entry_offset
    if ids_start > len(payload) - group_size * 2:
        raise ValueError("bone group IDs outside payload")
    global_ids = struct.unpack_from(">" + "H" * group_size, payload, ids_start)
    if max(global_ids) >= len(names):
        raise ValueError("bone group references unknown global ID")
    palette = [names[index] for index in global_ids]

    geometry_records, _, geometry_width = array(payload, geometry_base, 20, 4)
    _, vertex_set_offset, _, _, _ = struct.unpack_from(">5I", payload, geometry_records)
    vertex_set = geometry_base + vertex_set_offset
    vertex_set_records, _, _ = array(payload, vertex_set, 4, 1)
    field_array = geometry_base + struct.unpack_from(">I", payload, vertex_set_records)[0]
    field_records, field_count, field_width = array(payload, field_array, 20)
    fields = {}
    for index in range(field_count):
        offset, datum, fmt, count, _ = struct.unpack_from(">5I", payload, field_records + index * field_width)
        if datum in (2, 17, 18):
            fields[datum] = (geometry_base + offset, fmt, count)
    if set(fields) != {2, 17, 18}:
        raise ValueError("mesh-0 position/weight/index fields missing")
    position_offset, position_format, vertex_count = fields[2]
    weight_offset, weight_format, weight_count = fields[17]
    index_offset, index_format, index_count = fields[18]
    if (position_format, weight_format, index_format) != (5, 6, 8):
        raise ValueError("unexpected mesh-0 attribute formats")
    if vertex_count != weight_count or vertex_count != index_count:
        raise ValueError("mesh-0 attribute counts differ")

    positions = [struct.unpack_from(">3f", payload, position_offset + i * 12)
                 for i in range(vertex_count)]
    weights = [struct.unpack_from(">4f", payload, weight_offset + i * 16)
               for i in range(vertex_count)]
    indices = [struct.unpack_from(">4B", payload, index_offset + i * 4)
               for i in range(vertex_count)]
    centroids = {}
    for local_index, bone_name in enumerate(palette):
        total = 0.0
        sums = [0.0, 0.0, 0.0]
        for point, lanes, local_ids in zip(positions, weights, indices):
            if not all(math.isfinite(value) and value >= -1e-7 for value in lanes):
                raise ValueError("invalid mesh-0 skin weight")
            if abs(sum(lanes) - 1.0) > 1e-4:
                raise ValueError("mesh-0 vertex weights do not sum to one")
            if any(lanes[lane] > 0 and local_ids[lane] >= group_size for lane in range(4)):
                raise ValueError("active mesh-0 local bone index outside group")
            weight = sum(lanes[lane] for lane in range(4) if local_ids[lane] == local_index)
            total += weight
            for axis in range(3):
                sums[axis] += point[axis] * weight
        if total <= 0:
            raise ValueError(f"palette bone has no weighted vertices: {bone_name}")
        centroids[bone_name] = tuple(value / total for value in sums)
    return palette, centroids


def inspect_pair(xml_path: Path) -> dict:
    raw_xml = xml_path.read_bytes()
    if len(raw_xml) < 16 or raw_xml[4:8] != b"ESYS":
        raise ValueError("invalid face.xml wrapper")
    compressed_size = int.from_bytes(raw_xml[8:12], "big")
    decoded_size = int.from_bytes(raw_xml[12:16], "big")
    if compressed_size != len(raw_xml) - 16:
        raise ValueError("face.xml compressed-size mismatch")
    dec = zlib.decompressobj()
    xml_bytes = dec.decompress(raw_xml[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail or len(xml_bytes) != decoded_size:
        raise ValueError("face.xml stream incomplete")
    root = ET.fromstring(xml_bytes)
    nodes = [node for node in root.iter() if node.tag.split("}")[-1].lower() == "dif"]
    if len(nodes) != 1:
        raise ValueError("expected one DIF element")
    dif = base64.b64decode("".join((nodes[0].text or "").split()), validate=True)
    dif_report = inspect_dif(dif)
    dif_vectors = [
        struct.unpack_from(">3f", dif, 0xF0 + index * 16)
        for index in range(33)
    ]

    model = decode_wesys_model(xml_path.with_name("face_high_x360.model").read_bytes())
    palette, centroids = parse_model_geometry(model)
    named_pairs = []
    for index, name in enumerate(REFERENCE_ORDER):
        if name is not None and name in centroids:
            named_pairs.append((index, name, dif_vectors[index], centroids[name]))
    if len(named_pairs) != 30:
        raise ValueError(f"expected 30 named skf anchor/centroid pairs, got {len(named_pairs)}")
    if len({item[1] for item in named_pairs}) != 30:
        raise ValueError("candidate name list contains duplicates")
    source = [item[2] for item in named_pairs]
    target = [item[3] for item in named_pairs]
    offset, residual = fit_translation_rms(source, target)
    permutation = permutation_control(source, target)
    spatial_correlations = []
    for axis in range(3):
        spatial_correlations.append({
            "axis": axis,
            "pearson_across_named_slots": pearson(
                [point[axis] for point in source],
                [point[axis] for point in target],
            ),
        })
    return {
        "player_id": xml_path.parent.name,
        "dif_record_count": dif_report["repeated_record_count"],
        "mesh0_palette_count": len(palette),
        "named_anchor_centroid_pair_count": len(named_pairs),
        "named_anchor_names": [item[1] for item in named_pairs],
        "direct_same_name_rms": math.sqrt(sum(
            (source[i][axis] - target[i][axis]) ** 2
            for i in range(len(source)) for axis in range(3)
        ) / (len(source) * 3)),
        "best_translation_offset_centroid_minus_dif": list(offset),
        "best_translation_residual_rms": residual,
        "permutation_control": permutation,
        "within_sample_spatial_correlations": spatial_correlations,
    }


def build_report(root: Path) -> dict:
    accepted, rejected = [], []
    for path in sorted(root.rglob("face.xml")):
        try:
            accepted.append(inspect_pair(path))
        except Exception as exc:
            rejected.append({"xml_path": path.as_posix(), "reason": str(exc)})
    if len(accepted) < 2:
        raise ValueError("fewer than two complete FACE paired samples")
    if accepted[0]["named_anchor_names"] != accepted[1]["named_anchor_names"]:
        raise ValueError("named anchor order differs across complete samples")
    cross_player = []
    for axis in range(3):
        by_player = []
        for sample in accepted[:2]:
            by_player.append({name: value for name, value in zip(
                sample["named_anchor_names"], sample["_dif_vectors"]
            )})
        # Full cross-player deltas are reported by the per-sample spatial checks;
        # no cross-sample statistical claim is made by this tool.
        cross_player.append({"axis": axis, "comparison": "not used for acceptance"})
    return {
        "tool": "FACE DIF named-anchor vs weighted-centroid diagnostic",
        "scope": "FACE-only; read-only; no source modification; no decoder authorization",
        "accepted_complete_pairs": len(accepted),
        "rejected_or_incomplete_pairs": len(rejected),
        "samples": accepted,
        "rejected": rejected,
        "interpretation": (
            "Translation-only alignment is a diagnostic fit, not proof of same-name geometry "
            "correspondence. Compare each correct-name residual with the deterministic random "
            "permutation control. Weak or non-better-than-random results do not validate weighted "
            "centroids as the meaning of DIF records."
        ),
        "gate": "DIF-to-weighted-centroid semantics NOT PROVEN; production decoder NOT AUTHORIZED",
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_report(args.root)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "accepted_complete_pairs": report["accepted_complete_pairs"],
        "rejected_or_incomplete_pairs": report["rejected_or_incomplete_pairs"],
        "samples": [{
            "player_id": sample["player_id"],
            "direct_same_name_rms": sample["direct_same_name_rms"],
            "best_translation_residual_rms": sample["best_translation_residual_rms"],
            "permutation_control": sample["permutation_control"],
        } for sample in report["samples"]],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
