import math
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from pes18_face_100117_inverse_reference_audit import (
    basis_metrics,
    compare_shared_body_matrices,
    inverse_orthonormal_3x4,
    matrix4,
    multiply4,
    identity_residual,
    permutation_control,
)


class Player100117InverseReferenceAuditTests(unittest.TestCase):
    def test_inverse_orthonormal_transform_and_both_product_orders(self):
        body = [
            0.0, -1.0, 0.0, 1.0,
            1.0, 0.0, 0.0, 2.0,
            0.0, 0.0, 1.0, 3.0,
        ]
        face = inverse_orthonormal_3x4(body)
        self.assertTrue(basis_metrics(body)["proper_orthonormal_basis"])
        self.assertLess(identity_residual(multiply4(matrix4(face), matrix4(body))), 1e-12)
        self.assertLess(identity_residual(multiply4(matrix4(body), matrix4(face))), 1e-12)
        self.assertEqual(face, [0.0, 1.0, 0.0, -2.0,
                                -1.0, 0.0, 0.0, 1.0,
                                0.0, 0.0, 1.0, -3.0])

    def test_inverse_rejects_scaled_or_nonorthonormal_basis(self):
        scaled = [
            2.0, 0.0, 0.0, 1.0,
            0.0, 1.0, 0.0, 2.0,
            0.0, 0.0, 1.0, 3.0,
        ]
        self.assertFalse(basis_metrics(scaled)["proper_orthonormal_basis"])
        with self.assertRaisesRegex(ValueError, "proper orthonormal"):
            inverse_orthonormal_3x4(scaled)

    def test_body_skl_parent_is_not_silently_equated_to_render_parent(self):
        body = [
            0.0, -1.0, 0.0, 1.0,
            1.0, 0.0, 0.0, 2.0,
            0.0, 0.0, 1.0, 3.0,
        ]
        face = inverse_orthonormal_3x4(body)
        body_report = {
            "records": [
                {"index": 0, "name": "sk_root", "parent_index": -1,
                 "raw_float_payload_12": [1.0, 0.0, 0.0, 0.0,
                                          0.0, 1.0, 0.0, 0.0,
                                          0.0, 0.0, 1.0, 0.0]},
                {"index": 1, "name": "sk_head", "parent_index": 0,
                 "raw_float_payload_12": body},
            ]
        }
        candidate = {"nodes": [
            {"name": "sk_head", "render_parent": "render_head_helper",
             "render_parent_source": "external candidate"},
        ]}
        result = compare_shared_body_matrices(
            ["sk_head"], {"sk_head": tuple(face)}, body_report, candidate
        )
        self.assertEqual(result["compared_bones"], 1)
        self.assertEqual(result["supported_bones"], 1)
        self.assertEqual(result["inverse_candidate_matches_within_5e_5"], 1)
        row = result["per_bone"][0]
        self.assertEqual(row["body_skl_parent"], "sk_root")
        self.assertEqual(row["candidate_render_parent"], "render_head_helper")
        self.assertFalse(row["skl_parent_equals_candidate_render_parent"])
        self.assertLess(row["face_times_body_identity_residual"], 1e-12)
        self.assertLess(row["body_times_face_identity_residual"], 1e-12)
        self.assertTrue(result["two_sided_product_residual_below_5e_5"])

    def test_named_centroid_pairing_control_is_deterministic(self):
        inverse_positions = [
            (0.0, 0.0, 0.0),
            (1.0, 0.0, 0.0),
            (0.0, 1.0, 0.0),
            (0.0, 0.0, 1.0),
        ]
        centroids = [
            (0.01, 0.0, 0.0),
            (1.01, 0.0, 0.0),
            (0.0, 1.01, 0.0),
            (0.0, 0.0, 1.01),
        ]
        first = permutation_control(inverse_positions, centroids, seed=2026, iterations=100)
        second = permutation_control(inverse_positions, centroids, seed=2026, iterations=100)
        self.assertEqual(first, second)
        self.assertAlmostEqual(first["correct_name_pairing_rms"], math.sqrt(4 * 0.01 ** 2 / 12))


if __name__ == "__main__":
    unittest.main()
