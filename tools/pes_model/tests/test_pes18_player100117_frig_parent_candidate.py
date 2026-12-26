#!/usr/bin/env python3
from __future__ import annotations

import csv
import json
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_merge_player100117_body_face_hair_glb import write_glb, read_glb
from tools.pes_model.pes18_player100117_frig_parent_candidate import (
    CandidateError,
    build_candidate,
    world_matrices,
)


FIELDS = [
    "unit_index", "unit_type_id", "channel_count", "bone_count",
    "parent_ask_bone_index", "parent_ask_bone_name", "parent_unit_index",
    "ask_bone_indices", "ask_bone_names", "channel_indices",
    "frig_byte_offset", "frig_unit_bytes",
]


def gltf_matrix(tx=0.0, ty=0.0, tz=0.0):
    return [
        1.0, 0.0, 0.0, 0.0,
        0.0, 1.0, 0.0, 0.0,
        0.0, 0.0, 1.0, 0.0,
        tx, ty, tz, 1.0,
    ]


def make_merged_fixture(path: Path):
    nodes = [
        {"name": "MERGED_ROOT", "children": [1, 2, 3, 4, 5, 6]},
        {"name": "sk_head", "matrix": gltf_matrix(0, 1, 0)},
        {"name": "skf_jaw", "matrix": gltf_matrix(0, 1.1, 0)},
        {"name": "skf_lip_b_l", "matrix": gltf_matrix(0.1, 1.2, 0)},
        {"name": "PES18_HAIR_sk_head", "matrix": gltf_matrix(0, 1, 0)},
        {"name": "PES18_HAIR_skf_jaw", "matrix": gltf_matrix(0, 1.1, 0)},
        {"name": "PES18_HAIR_static_mesh", "mesh": 0},
    ]
    doc = {
        "asset": {"version": "2.0"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": nodes,
        "meshes": [{"name": "hair_static", "primitives": []}],
        "skins": [
            {"name": "BODY_DIAGNOSTIC_SKIN", "skeleton": 0, "joints": [1]},
            {"name": "FACE_DIAGNOSTIC_SKIN", "skeleton": 0, "joints": [1, 2, 3]},
            {"name": "HAIR_DIAGNOSTIC_SKIN", "skeleton": 0, "joints": [4, 5]},
        ],
        "buffers": [{"byteLength": 0}],
        "bufferViews": [],
        "accessors": [],
    }
    write_glb(doc, bytearray(), path)


def write_frig_fixture(path: Path, include_jaw_parent=True):
    rows = [
        {
            "unit_index": 0, "unit_type_id": 1, "channel_count": 2, "bone_count": 0,
            "parent_ask_bone_index": "", "parent_ask_bone_name": "", "parent_unit_index": "",
            "ask_bone_indices": "", "ask_bone_names": "", "channel_indices": "0;1",
            "frig_byte_offset": "0xb0", "frig_unit_bytes": 32,
        },
        {
            "unit_index": 1, "unit_type_id": 7, "channel_count": 2, "bone_count": 1,
            "parent_ask_bone_index": "", "parent_ask_bone_name": "", "parent_unit_index": 0,
            "ask_bone_indices": 0, "ask_bone_names": "skf_head", "channel_indices": "2;3",
            "frig_byte_offset": "0xd0", "frig_unit_bytes": 32,
        },
        {
            "unit_index": 2, "unit_type_id": 4, "channel_count": 1, "bone_count": 1,
            "parent_ask_bone_index": 0, "parent_ask_bone_name": "skf_head", "parent_unit_index": 1,
            "ask_bone_indices": 1, "ask_bone_names": "skf_jaw", "channel_indices": "4",
            "frig_byte_offset": "0xf0", "frig_unit_bytes": 32,
        },
        {
            "unit_index": 3, "unit_type_id": 5, "channel_count": 2, "bone_count": 1,
            "parent_ask_bone_index": 1 if include_jaw_parent else 0,
            "parent_ask_bone_name": "skf_jaw" if include_jaw_parent else "skf_head",
            "parent_unit_index": 2 if include_jaw_parent else 1,
            "ask_bone_indices": 2, "ask_bone_names": "skf_lip_b_l", "channel_indices": "5;6",
            "frig_byte_offset": "0x110", "frig_unit_bytes": 32,
        },
    ]
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=FIELDS)
        writer.writeheader()
        writer.writerows(rows)


def parent_map(doc):
    return {
        child: parent
        for parent, node in enumerate(doc["nodes"])
        for child in node.get("children", [])
    }


class Player100117FrigCandidateTests(unittest.TestCase):
    def test_reparents_face_and_reuses_only_transform_matching_hair_joints(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            source, csv_path = root / "merged.glb", root / "frig.csv"
            output, report_path = root / "candidate.glb", root / "candidate.json"
            make_merged_fixture(source)
            write_frig_fixture(csv_path)

            report = build_candidate(source, csv_path, output, report_path)
            doc, _ = read_glb(output)
            parents = parent_map(doc)
            by_name = {node.get("name"): i for i, node in enumerate(doc["nodes"]) if node.get("name")}

            self.assertEqual(parents[by_name["skf_jaw"]], by_name["sk_head"])
            self.assertEqual(parents[by_name["skf_lip_b_l"]], by_name["skf_jaw"])
            hair_skin = next(s for s in doc["skins"] if s["name"] == "HAIR_DIAGNOSTIC_SKIN")
            self.assertEqual(hair_skin["joints"], [by_name["sk_head"], by_name["skf_jaw"]])
            self.assertEqual(report["hair_joint_reuse"]["matched_count"], 2)
            self.assertEqual(report["face_hierarchy"]["frig_unit_count"], 4)
            self.assertEqual(report["face_hierarchy"]["mapped_edge_count"], 2)
            self.assertLessEqual(report["face_hierarchy"]["final_max_world_rest_matrix_error"], 5e-5)
            self.assertFalse(report["production_gates"]["renderer_parent_equivalence_verified"])
            self.assertFalse(report["production_gates"]["production_player_assignment_approved"])

    def test_does_not_invent_jaw_edge_when_frig_declares_head_parent(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            source, csv_path = root / "merged.glb", root / "frig.csv"
            output, report_path = root / "candidate.glb", root / "candidate.json"
            make_merged_fixture(source)
            write_frig_fixture(csv_path, include_jaw_parent=False)

            report = build_candidate(source, csv_path, output, report_path)
            doc, _ = read_glb(output)
            by_name = {node.get("name"): i for i, node in enumerate(doc["nodes"]) if node.get("name")}
            parents = parent_map(doc)
            self.assertEqual(parents[by_name["skf_jaw"]], by_name["sk_head"])
            self.assertEqual(parents[by_name["skf_lip_b_l"]], by_name["sk_head"])
            self.assertTrue(any(x["bone"] == "skf_lip_b_l" for x in report["face_hierarchy"]["edges"]))
            self.assertEqual(report["face_hierarchy"]["unresolved_bones"], [])
            
    def test_rejects_invalid_parent_unit_reference(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            csv_path = root / "frig.csv"
            write_frig_fixture(csv_path)
            with csv_path.open("r", encoding="utf-8", newline="") as stream:
                rows = list(csv.DictReader(stream))
            rows[2]["parent_unit_index"] = "99"
            with csv_path.open("w", encoding="utf-8", newline="") as stream:
                writer = csv.DictWriter(stream, fieldnames=FIELDS)
                writer.writeheader()
                writer.writerows(rows)
            source, output, report_path = root / "merged.glb", root / "candidate.glb", root / "candidate.json"
            make_merged_fixture(source)
            with self.assertRaises(CandidateError):
                build_candidate(source, csv_path, output, report_path)


if __name__ == "__main__":
    unittest.main()
