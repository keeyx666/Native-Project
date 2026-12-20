import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_skin_group_audit import matrix_metrics


class FaceV19TransformMatrixTests(unittest.TestCase):
    def test_identity_basis_passes(self):
        result = matrix_metrics([(1,0,0,0, 0,1,0,0, 0,0,1,0)])
        self.assertTrue(result["basis_is_orthonormal_proper_rotation"])
        self.assertAlmostEqual(result["determinant_min"], 1.0)

    def test_scaled_basis_fails(self):
        result = matrix_metrics([(2,0,0,0, 0,1,0,0, 0,0,1,0)])
        self.assertFalse(result["basis_is_orthonormal_proper_rotation"])

    def test_reflection_fails(self):
        result = matrix_metrics([(-1,0,0,0, 0,1,0,0, 0,0,1,0)])
        self.assertFalse(result["basis_is_orthonormal_proper_rotation"])


if __name__ == "__main__":
    unittest.main()
