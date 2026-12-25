import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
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

    def test_candidate_parent_mismatches_are_not_promoted(self):
        candidate = {
            "face_bone_count": 40,
            "nodes": [
                {"name":"skf_jaw","render_parent":"sk_neck","render_parent_source":"PES2018 PesSkeletonData.py"},
                {"name":"sk_neck","render_parent":None,"render_parent_source":"PES2018 PesSkeletonData.py"},
                {"name":"skf_eye_l","render_parent":"sk_neck","render_parent_source":"PES2018 PesSkeletonData.py","reference_position":[0,0,0]},
                {"name":"skf_eye_r","render_parent":"sk_neck","render_parent_source":"PES2018 PesSkeletonData.py","reference_position":[0,0,0]},
                {"name":"sk_belly","render_parent":None,"render_parent_source":"Body Global body.skl","body_global_record":{"body_skl_index":0}},
                {"name":"sk_shoulder_l","render_parent":"sk_neck","render_parent_source":"Body Global body.skl","body_global_record":{"body_skl_index":1}},
                {"name":"sk_shoulder_r","render_parent":"sk_neck","render_parent_source":"Body Global body.skl","body_global_record":{"body_skl_index":2}},
            ]
        }
        reference = {
            "render_parents":{"skf_jaw":"sk_head","sk_neck":None,"skf_eye_l":"skf_glabella","skf_eye_r":"skf_glabella"},
            "positions":{"skf_eye_l":[0,0,0],"skf_eye_r":[0,0,0]},
            "source_bone_rows":2,"source_face_rows":3
        }
        body = {
            "sk_belly":{"index":0,"parent_index":-1},
            "sk_shoulder_l":{"index":1,"parent_index":-1},
            "sk_shoulder_r":{"index":2,"parent_index":-1},
        }
        body_index = {row["index"]:row for row in body.values()}
        result = validate_candidate(candidate, reference, body, body_index)
        self.assertFalse(result["all_candidate_edges_match_pinned_references"])
        self.assertGreater(result["render_parent_mismatch_count"],0)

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
