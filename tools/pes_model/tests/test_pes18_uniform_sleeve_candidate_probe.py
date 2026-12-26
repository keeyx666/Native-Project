import unittest
from tools.pes_model.pes18_uniform_sleeve_candidate_probe import matrix_crosswalk

class SleeveCandidateCrosswalkTests(unittest.TestCase):
    def test_matrix_delta_and_bone_coverage(self):
        reference = {"bone_matrices_in_file_order": [
            {"bone_name":"sk_upperarm_l","raw_float32_values":[1.0,0.0,0.0,1.0]},
            {"bone_name":"sk_forearm_l","raw_float32_values":[0.0,1.0,0.0,2.0]},
        ]}
        candidate = {"bone_matrices_in_file_order": [
            {"bone_name":"sk_upperarm_l","raw_float32_values":[1.0,0.0,0.0,1.00001]},
            {"bone_name":"sk_hand_l","raw_float32_values":[0.0,0.0,1.0,0.0]},
        ]}
        result=matrix_crosswalk(reference,candidate)
        self.assertEqual(result["common_bone_count"],1)
        self.assertEqual(result["reference_only"],["sk_forearm_l"])
        self.assertEqual(result["candidate_only"],["sk_hand_l"])
        self.assertAlmostEqual(result["max_common_inverse_bind_abs_delta"],0.00001,places=8)

    def test_empty_overlap_never_claims_compatibility(self):
        result=matrix_crosswalk(
            {"bone_matrices_in_file_order":[{"bone_name":"A","values":[1.0]}]},
            {"bone_matrices_in_file_order":[{"bone_name":"B","values":[1.0]}]},
        )
        self.assertEqual(result["common_bone_count"],0)
        self.assertIsNone(result["max_common_inverse_bind_abs_delta"])

if __name__ == "__main__":
    unittest.main(verbosity=2)
