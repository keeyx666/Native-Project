from __future__ import annotations

import unittest

from tools.pes_model.pes18_boots_body_bind_crosswalk import (
    CrosswalkError,
    matrix4_from_3x4,
    matrix_inverse,
    matrix_multiply,
    matrix_relation_rows,
)


def transform(angle, x, y, z):
    import math
    c, s = math.cos(angle), math.sin(angle)
    return matrix4_from_3x4([
        c, -s, 0, x,
        s, c, 0, y,
        0, 0, 1, z,
    ])


class BootsBodyBindCrosswalkTests(unittest.TestCase):
    def test_inverse_is_two_sided_for_affine_translation(self):
        matrix = transform(0.25, 2.0, -3.0, 0.5)
        inverse = matrix_inverse(matrix)
        identity = matrix_multiply(matrix, inverse)
        self.assertLess(max(abs(identity[r][c] - (1.0 if r == c else 0.0))
                            for r in range(4) for c in range(4)), 1e-12)

    def test_left_multiplication_reports_one_shared_transform(self):
        body = {
            "sk_leg_l": transform(0.2, 0.1, 0.2, 0.3),
            "sk_foot_l": transform(-0.3, 0.4, 0.5, 0.6),
        }
        shared = transform(0.7, 1.5, -0.7, 2.0)
        boots = {name: matrix_multiply(shared, matrix) for name, matrix in body.items()}
        result = matrix_relation_rows(boots, body)
        self.assertTrue(result["boot_times_inverse_body"]["consistent_with_one_shared_transform"])
        self.assertFalse(result["inverse_body_times_boot"]["consistent_with_one_shared_transform"])
        self.assertLess(result["boot_times_inverse_body"]["max_cross_bone_matrix_deviation"], 1e-12)

    def test_right_multiplication_reports_one_shared_transform(self):
        body = {
            "sk_leg_l": transform(0.2, 0.1, 0.2, 0.3),
            "sk_foot_l": transform(-0.3, 0.4, 0.5, 0.6),
        }
        shared = transform(0.7, 1.5, -0.7, 2.0)
        boots = {name: matrix_multiply(matrix, shared) for name, matrix in body.items()}
        result = matrix_relation_rows(boots, body)
        self.assertTrue(result["inverse_body_times_boot"]["consistent_with_one_shared_transform"])
        self.assertFalse(result["boot_times_inverse_body"]["consistent_with_one_shared_transform"])
        self.assertLess(result["inverse_body_times_boot"]["max_cross_bone_matrix_deviation"], 1e-12)

    def test_unrelated_bone_matrices_do_not_pass_shared_transform_gate(self):
        body = {
            "sk_leg_l": transform(0.2, 0.1, 0.2, 0.3),
            "sk_foot_l": transform(-0.3, 0.4, 0.5, 0.6),
        }
        boots = {
            "sk_leg_l": transform(0.5, 1.0, 2.0, 3.0),
            "sk_foot_l": transform(-0.9, 4.0, 5.0, 6.0),
        }
        result = matrix_relation_rows(boots, body)
        self.assertFalse(result["boot_times_inverse_body"]["consistent_with_one_shared_transform"])
        self.assertFalse(result["inverse_body_times_boot"]["consistent_with_one_shared_transform"])

    def test_rejects_non_finite_or_incomplete_3x4_matrices(self):
        with self.assertRaises(CrosswalkError):
            matrix4_from_3x4([1.0] * 11)
        with self.assertRaises(CrosswalkError):
            matrix4_from_3x4([float("nan")] + [0.0] * 11)


if __name__ == "__main__":
    unittest.main()
