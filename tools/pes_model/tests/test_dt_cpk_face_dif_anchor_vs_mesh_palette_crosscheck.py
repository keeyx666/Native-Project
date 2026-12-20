import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from dt_cpk_face_dif_anchor_vs_mesh_palette_crosscheck import compare_name_sets


FACIAL_NAMES = """
skf_jaw skf_brow_o_l skf_brow_i_l skf_brow_i_r skf_brow_o_r
skf_glabella skf_eyelid_t_l skf_eyelid_b_l skf_eyelid_b_r skf_eyelid_t_r
skf_nose skf_nosewing_l skf_nosewing_r skf_cheek_l skf_cheek_r
skf_orbicularisoculi_b_r skf_orbicularisoculi_b_l skf_cheek_s_l skf_cheek_s_r
skf_nasolabialfold_t_l skf_nasolabialfold_t_r skf_lip_t_l skf_lip_t_c
skf_lip_t_r skf_lip_volume skf_lip_s_l skf_lip_s_r skf_lip_b_l
skf_lip_b_r skf_doublechin skf_lip_b_c
""".split()


class FaceDifAnchorPaletteTests(unittest.TestCase):
    def test_equal_counts_do_not_mean_equal_name_sets(self):
        palette = FACIAL_NAMES + ["sk_head", "sk_neck"]
        anchors = set(FACIAL_NAMES) | {"skf_eye_r", "skf_eye_l"}
        result = compare_name_sets(palette, anchors)
        self.assertEqual(result["palette_count"], 33)
        self.assertEqual(result["facial_anchor_candidate_count"], 33)
        self.assertEqual(len(result["intersection"]), 31)
        self.assertEqual(result["palette_only"], ["sk_head", "sk_neck"])
        self.assertEqual(result["facial_anchor_only"], ["skf_eye_l", "skf_eye_r"])
        self.assertFalse(result["same_set"])

    def test_rejects_duplicate_palette_names(self):
        palette = FACIAL_NAMES + ["sk_head", "sk_head"]
        anchors = set(FACIAL_NAMES) | {"skf_eye_r", "skf_eye_l"}
        with self.assertRaisesRegex(ValueError, "33 unique"):
            compare_name_sets(palette, anchors)


if __name__ == "__main__":
    unittest.main()
