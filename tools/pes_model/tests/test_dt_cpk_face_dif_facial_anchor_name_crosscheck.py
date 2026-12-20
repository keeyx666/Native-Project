import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from dt_cpk_face_dif_facial_anchor_name_crosscheck import (
    REFERENCE_ORDER,
    reconcile_reference_names,
)


FACIAL_NAMES = """
skf_jaw
skf_brow_o_l
skf_brow_i_l
skf_brow_i_r
skf_brow_o_r
skf_glabella
skf_eyelid_t_l
skf_eyelid_b_l
skf_eyelid_b_r
skf_eyelid_t_r
skf_nose
skf_nosewing_l
skf_nosewing_r
skf_cheek_l
skf_cheek_r
skf_orbicularisoculi_b_r
skf_orbicularisoculi_b_l
skf_cheek_s_l
skf_cheek_s_r
skf_nasolabialfold_t_l
skf_nasolabialfold_t_r
skf_lip_t_l
skf_lip_t_c
skf_lip_t_r
skf_lip_volume
skf_lip_s_l
skf_lip_s_r
skf_lip_b_l
skf_lip_b_r
skf_doublechin
skf_lip_b_c
""".split()


class FaceDifFacialAnchorNameTests(unittest.TestCase):
    def test_reference_has_33_slots_with_explicit_eye_order(self):
        self.assertEqual(len(REFERENCE_ORDER), 33)
        self.assertEqual(REFERENCE_ORDER[6], "skf_eye_r")
        self.assertEqual(REFERENCE_ORDER[7], "skf_eye_l")
        self.assertIsNone(REFERENCE_ORDER[16])

    def test_name_set_closure_finds_only_omitted_cheek_r(self):
        result = reconcile_reference_names(FACIAL_NAMES)
        self.assertEqual(result["explicit_name_count"], 32)
        self.assertEqual(result["missing_name_from_set_closure"], "skf_cheek_r")
        self.assertEqual(result["extra_names"], [])

    def test_rejects_duplicate_or_incomplete_skeleton_names(self):
        with self.assertRaisesRegex(ValueError, "31 unique"):
            reconcile_reference_names(FACIAL_NAMES[:-1])
        with self.assertRaisesRegex(ValueError, "31 unique"):
            reconcile_reference_names(FACIAL_NAMES + [FACIAL_NAMES[0]])


if __name__ == "__main__":
    unittest.main()
