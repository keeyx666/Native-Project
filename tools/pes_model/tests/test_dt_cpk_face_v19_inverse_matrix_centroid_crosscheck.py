import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from dt_cpk_face_v19_inverse_matrix_centroid_crosscheck import (
    inverse_translation,
    matrix_basis_metrics,
    permutation_control,
)


class FaceV19InverseMatrixCentroidTests(unittest.TestCase):
    def test_inverse_translation_for_identity_basis(self):
        self.assertEqual(
            inverse_translation((1, 0, 0, 1, 0, 1, 0, 2, 0, 0, 1, 3)),
            (-1, -2, -3),
        )

    def test_inverse_translation_for_reflected_axis_rotation(self):
        self.assertEqual(
            inverse_translation((1, 0, 0, 1, 0, -1, 0, 2, 0, 0, -1, 3)),
            (-1, 2, 3),
        )

    def test_matrix_basis_metrics_rejects_scaled_basis(self):
        identity = (1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0)
        scaled = (2, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0)
        self.assertTrue(matrix_basis_metrics(identity)["proper_orthonormal_basis"])
        self.assertFalse(matrix_basis_metrics(scaled)["proper_orthonormal_basis"])

    def test_permutation_control_is_deterministic(self):
        a = [(0.0, 0.0, 0.0), (1.0, 0.0, 0.0), (0.0, 1.0, 0.0)]
        b = [(0.1, 0.0, 0.0), (1.1, 0.0, 0.0), (0.1, 1.0, 0.0)]
        first = permutation_control(a, b, seed=2026, iterations=50)
        second = permutation_control(a, b, seed=2026, iterations=50)
        self.assertEqual(first, second)
        self.assertAlmostEqual(first["correct_name_pairing_rms"], (0.01 / 3.0) ** 0.5)


if __name__ == "__main__":
    unittest.main()
