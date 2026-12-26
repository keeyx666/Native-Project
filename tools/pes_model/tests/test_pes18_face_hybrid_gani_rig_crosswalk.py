import unittest

from tools.pes_model.pes18_face_hybrid_gani_rig_crosswalk import build_crosswalk


class HybridGaniRigCrosswalkTests(unittest.TestCase):
    def setUp(self):
        self.ask = [
            {"index": 0, "name": "skf_head"},
            {"index": 1, "name": "skf_jaw"},
            {"index": 2, "name": "NMdriverB"},
        ]

    def test_head_alias_is_explicitly_candidate_only(self):
        result = build_crosswalk(self.ask, ["FACE_HYBRID_sk_head", "FACE_HYBRID_skf_jaw"], {0: 10, 1: 20})
        self.assertEqual(result["candidate_alias_count"], 1)
        self.assertEqual(result["rows"][1]["mapping_status"], "candidate_alias_skf_head_to_sk_head")
        self.assertEqual(result["rows"][1]["weighted_vertex_count"], 10)

    def test_exact_name_match_is_separate_from_alias(self):
        result = build_crosswalk(self.ask, ["FACE_HYBRID_sk_head", "FACE_HYBRID_skf_jaw"], {0: 10, 1: 20})
        self.assertEqual(result["exact_name_count"], 1)
        self.assertEqual(result["rows"][2]["mapping_status"], "exact_name")

    def test_nm_driver_remains_unmatched_and_not_guessed_as_lip_volume(self):
        result = build_crosswalk(self.ask, ["FACE_HYBRID_sk_head", "FACE_HYBRID_skf_jaw",
                                            "FACE_HYBRID_skf_lip_volume"], {0: 10, 1: 20, 2: 4})
        self.assertEqual(result["unmatched_count"], 1)
        self.assertEqual(result["rows"][3]["mapping_status"], "unmatched")
        self.assertIsNone(result["rows"][3]["candidate_joint_name"])

    def test_unit_indices_keep_root_separate_from_ask_bone_indices(self):
        result = build_crosswalk(self.ask, ["FACE_HYBRID_sk_head", "FACE_HYBRID_skf_jaw"], {0: 10, 1: 20})
        self.assertEqual(result["rows"][0]["unit_index"], 0)
        self.assertIsNone(result["rows"][0]["ask_bone_index"])
        self.assertEqual(result["rows"][1]["unit_index"], 1)
        self.assertEqual(result["rows"][1]["ask_bone_index"], 0)


if __name__ == "__main__":
    unittest.main()
