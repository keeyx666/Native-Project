#!/usr/bin/env python3
"""Structural tests for the user-approved FACE/Body Global hierarchy candidate."""
from __future__ import annotations
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[3]
CANDIDATE = ROOT / "assets/pes18-x360-model-audit/face-hybrid-render-hierarchy-candidate.json"

class FaceHybridHierarchyCandidateTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data = json.loads(CANDIDATE.read_text(encoding="utf-8"))
        cls.nodes = cls.data["nodes"]
        cls.by_name = {node["name"]: node for node in cls.nodes}

    def test_expected_face_and_helper_node_counts(self):
        self.assertEqual(self.data["face_bone_count"], 40)
        self.assertEqual(len(self.nodes), 45)
        self.assertEqual(len(self.by_name), 45)

    def test_every_parent_resolves(self):
        for node in self.nodes:
            parent = node["render_parent"]
            self.assertTrue(parent is None or parent in self.by_name, node["name"])

    def test_hierarchy_is_acyclic(self):
        state = {}
        def visit(name):
            status = state.get(name, 0)
            self.assertNotEqual(status, 1, f"cycle at {name}")
            if status == 2:
                return
            state[name] = 1
            parent = self.by_name[name]["render_parent"]
            if parent is not None:
                visit(parent)
            state[name] = 2
        for name in self.by_name:
            visit(name)

    def test_body_global_core_chain_is_preserved(self):
        self.assertEqual(self.by_name["sk_chest"]["render_parent"], "sk_belly")
        self.assertEqual(self.by_name["sk_neck"]["render_parent"], "sk_chest")
        self.assertEqual(self.by_name["sk_head"]["render_parent"], "sk_neck")

    def test_eye_helpers_are_translation_only_and_not_face_palette_bones(self):
        for name in ("skf_eye_l", "skf_eye_r"):
            node = self.by_name[name]
            self.assertFalse(node["face_model_section5"])
            self.assertFalse(node["face_model_matrix"])
            self.assertEqual(len(node["reference_position"]), 3)
            self.assertEqual(node["transform_status"], "translation-only helper; rotation not supplied by FACE MODEL")

    def test_export_gate_remains_closed(self):
        self.assertEqual(self.data["status"], "candidate_not_glb_ready")
        self.assertTrue(self.data["validation"]["all_parent_references_resolve"])
        self.assertTrue(self.data["validation"]["cycles_checked_by_name_graph"])

if __name__ == "__main__":
    unittest.main()
