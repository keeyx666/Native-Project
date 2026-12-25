import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from pes2018_face_model_body_skl_matrix_crosswalk import (
    basis_metrics,
    inverse_orthonormal_affine,
    _compose_affine,
    _identity_error,
    validate_body_skl_audit,
)


class FaceBodyMatrixCrosswalkTests(unittest.TestCase):
    def test_identity_basis_is_proper_rotation(self):
        matrix = [[1.0, 0.0, 0.0, 0.0],
                  [0.0, 1.0, 0.0, 0.0],
                  [0.0, 0.0, 1.0, 0.0]]
        self.assertTrue(basis_metrics(matrix)["proper_orthonormal_basis"])

    def test_scaled_basis_is_rejected(self):
        matrix = [[2.0, 0.0, 0.0, 0.0],
                  [0.0, 1.0, 0.0, 0.0],
                  [0.0, 0.0, 1.0, 0.0]]
        self.assertFalse(basis_metrics(matrix)["proper_orthonormal_basis"])

    def test_reflection_basis_is_rejected(self):
        matrix = [[-1.0, 0.0, 0.0, 0.0],
                  [0.0, 1.0, 0.0, 0.0],
                  [0.0, 0.0, 1.0, 0.0]]
        self.assertFalse(basis_metrics(matrix)["proper_orthonormal_basis"])

    def test_inverse_of_rotated_translated_transform(self):
        matrix = [[0.0, -1.0, 0.0, 2.0],
                  [1.0, 0.0, 0.0, -3.0],
                  [0.0, 0.0, 1.0, 4.0]]
        inverse = inverse_orthonormal_affine(matrix)
        self.assertLess(_identity_error(_compose_affine(matrix, inverse)), 1e-12)
        self.assertLess(_identity_error(_compose_affine(inverse, matrix)), 1e-12)

    def test_rejects_unpinned_body_skl_source(self):
        with self.assertRaisesRegex(ValueError, "pinned dt32 source"):
            validate_body_skl_audit({
                "format": "keeyx-pes2018-wesys-skl-v1",
                "source_sha256": "0" * 64,
            })


if __name__ == "__main__":
    unittest.main()
