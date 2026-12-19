import importlib.util
import math
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "x360_face_transform_diagnostic.py"
SPEC = importlib.util.spec_from_file_location("x360_face_transform_diagnostic", SCRIPT)
MOD = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MOD)


def matrix(tx=0.0, ty=0.0, tz=0.0):
    return [1, 0, 0, tx, 0, 1, 0, ty, 0, 0, 1, tz]


class TransformDiagnosticTests(unittest.TestCase):
    def setUp(self):
        self.bones = [
            {"name": "sk_neck", "matrix": matrix(0, 1, 0)},
            {"name": "sk_head", "matrix": matrix(0, 0.1, 0)},
            {"name": "skf_jaw", "matrix": matrix(0, -0.02, 0)},
        ]

    def test_unknown_parent_stays_root_in_confirmed_graph(self):
        edges = [{"child": "sk_head", "parent": "sk_neck",
                  "provenance": "reference", "confidence": "hypothesis"}]
        report = MOD.evaluate(self.bones, edges, {"confirmed_x360"})
        self.assertEqual(report["edges_used"], 0)
        self.assertEqual(report["roots_or_unknown"], 3)

    def test_hypothesis_is_separate_from_confirmed(self):
        edges = [{"child": "sk_head", "parent": "sk_neck",
                  "provenance": "PES2018_reference", "confidence": "hypothesis"}]
        confirmed = MOD.evaluate(self.bones, edges, {"confirmed_x360"})
        diagnostic = MOD.evaluate(self.bones, edges, {"confirmed_x360", "hypothesis", "reference_only"})
        self.assertEqual(confirmed["edges_used"], 0)
        self.assertEqual(diagnostic["edges_used"], 1)
        head = next(x for x in diagnostic["transforms"] if x["name"] == "sk_head")
        self.assertAlmostEqual(head["world_matrix"][7], 1.1)

    def test_confirmed_edge_composes_parent_times_local(self):
        edges = [{"child": "sk_head", "parent": "sk_neck",
                  "provenance": "fixture", "confidence": "confirmed_x360"}]
        report = MOD.evaluate(self.bones, edges, {"confirmed_x360"})
        head = next(x for x in report["transforms"] if x["name"] == "sk_head")
        self.assertAlmostEqual(head["world_matrix"][7], 1.1)

    def test_unknown_parent_is_reported_not_guessed(self):
        edges = [{"child": "sk_head", "parent": "missing",
                  "provenance": "fixture", "confidence": "hypothesis"}]
        report = MOD.evaluate(self.bones, edges, {"hypothesis"})
        self.assertEqual(report["edges_used"], 0)
        self.assertEqual(report["ignored_edges"][0]["reason"], "unknown_parent")

    def test_cycle_rejected(self):
        edges = [
            {"child": "sk_neck", "parent": "sk_head", "confidence": "hypothesis"},
            {"child": "sk_head", "parent": "sk_neck", "confidence": "hypothesis"},
        ]
        with self.assertRaises(MOD.InvalidInput):
            MOD.evaluate(self.bones, edges, {"hypothesis"})

    def test_conflicting_parent_rejected(self):
        edges = [
            {"child": "sk_head", "parent": "sk_neck", "confidence": "hypothesis"},
            {"child": "sk_head", "parent": "skf_jaw", "confidence": "hypothesis"},
        ]
        with self.assertRaises(MOD.InvalidInput):
            MOD.evaluate(self.bones, edges, {"hypothesis"})

    def test_non_finite_matrix_rejected(self):
        bones = [{"name": "bad", "matrix": matrix(float("nan"), 0, 0)}]
        with self.assertRaises(MOD.InvalidInput):
            MOD.evaluate(bones, [], set())

    def test_bad_matrix_length_rejected(self):
        with self.assertRaises(MOD.InvalidInput):
            MOD.evaluate([{"name": "bad", "matrix": [1, 2, 3]}], [], set())

    def test_duplicate_bone_name_rejected(self):
        bones = self.bones + [{"name": "sk_head", "matrix": matrix()}]
        with self.assertRaises(MOD.InvalidInput):
            MOD.evaluate(bones, [], set())


if __name__ == "__main__":
    unittest.main()
