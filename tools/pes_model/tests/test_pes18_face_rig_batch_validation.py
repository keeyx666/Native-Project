import json
import sys
import tempfile
import unittest
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from pes18_face_rig_batch_validation import (
    REFERENCE_COMMIT, REFERENCE_BLOB, parse_reference_source, validate_candidate
)
from dt_cpk_face_v19_hybrid_cpu_skinning_audit import (
    evaluate_candidate_pose, identity, max_matrix_delta
)


class FaceRigReferenceBatchTests(unittest.TestCase):
    def test_parses_literal_positions_and_distinct_parent_sources(self):
        source = '''
for (name, position) in [
    ("skf_jaw", (0.0, 1.0, 0.0)),
    ("skf_eye_l", (0.1, 1.1, 0.0)),
]:
    pass
for (name, sklParent, renderParent, startPosition, endPosition) in [
    ("sk_head", "sk_neck", "sk_neck", "sk_head", "end_sk_head"),
]:
    pass
for (name, renderParent, directionVector) in [
    ("skf_jaw", "sk_head", (0, 0, 1)),
    ("skf_eye_l", "skf_glabella", (0, 0, 1)),
]:
    pass
'''
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "PesSkeletonData.py"
            path.write_text(source, encoding="utf-8")
            parsed = parse_reference_source(path)
        self.assertEqual(parsed["positions"]["skf_jaw"], [0.0, 1.0, 0.0])
        self.assertEqual(parsed["render_parents"]["sk_head"], "sk_neck")
        self.assertEqual(parsed["render_parents"]["skf_eye_l"], "skf_glabella")

    def test_candidate_parent_mismatch_is_not_promoted(self):
        candidate_path = PROJECT_ROOT / "assets/pes18-x360-model-audit/face-hybrid-render-hierarchy-candidate.json"
        candidate = json.loads(candidate_path.read_text(encoding="utf-8"))
        by_name = {row["name"]: row for row in candidate["nodes"]}
        reference = {
            "render_parents": {
                row["name"]: row["render_parent"]
                for row in candidate["nodes"]
                if row["render_parent_source"] == "PES2018 PesSkeletonData.py"
            },
            "positions": {
                name: by_name[name]["reference_position"]
                for name in ("skf_eye_l", "skf_eye_r")
            },
            "source_bone_rows": 20,
            "source_face_rows": 20,
        }
        body_by_name = {
            "sk_belly": {"name":"sk_belly","index":0,"parent_index":-1},
            "sk_chest": {"name":"sk_chest","index":3,"parent_index":0},
            "sk_shoulder_l": {"name":"sk_shoulder_l","index":7,"parent_index":3},
            "sk_shoulder_r": {"name":"sk_shoulder_r","index":8,"parent_index":3},
        }
        body_by_index = {row["index"]:row for row in body_by_name.values()}
        by_name["skf_jaw"]["render_parent"] = "sk_neck"
        result = validate_candidate(candidate, reference, body_by_name, body_by_index)
        self.assertFalse(result["all_candidate_edges_match_pinned_references"])
        self.assertGreater(result["render_parent_mismatch_count"], 0)

    def test_controlled_jaw_pose_changes_driver_and_descendant_world(self):
        nodes = {
            "sk_head":{"render_parent":None},
            "skf_jaw":{"render_parent":"sk_head"},
            "skf_lip_volume":{"render_parent":"skf_jaw"},
        }
        identity4 = identity()
        locals_ = {name:[row[:] for row in identity4] for name in nodes}
        before = [row[:] for row in locals_["skf_jaw"]]
        posed, descendants = evaluate_candidate_pose(nodes, locals_, "skf_jaw", 8.0)
        self.assertIn("skf_lip_volume", descendants)
        self.assertGreater(max_matrix_delta(posed["skf_jaw"], identity4), 1e-4)
        self.assertEqual(locals_["skf_jaw"], before)

    def test_reference_pin_is_immutable(self):
        self.assertEqual(REFERENCE_COMMIT, "353ac378daf33de8247d02561b93004bd5a38fdd")
        self.assertEqual(REFERENCE_BLOB, "56da7eebf98716f022848481ac44a4d9ab9c7bfa")


if __name__ == "__main__":
    unittest.main()
