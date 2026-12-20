import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from dt_cpk_face_dif_named_anchor_centroid_diagnostic import (
    fit_translation_rms,
    pearson,
    permutation_control,
)


class FaceDifNamedAnchorCentroidTests(unittest.TestCase):
    def test_translation_fit_recovers_constant_offset(self):
        source = [(0.0, 0.0, 0.0), (1.0, 2.0, 3.0), (-1.0, 1.0, 2.0)]
        target = [(2.0, 3.0, 4.0), (3.0, 5.0, 7.0), (1.0, 4.0, 6.0)]
        offset, residual = fit_translation_rms(source, target)
        self.assertEqual(offset, (2.0, 3.0, 4.0))
        self.assertAlmostEqual(residual, 0.0)

    def test_pearson_detects_linear_relationship(self):
        self.assertAlmostEqual(pearson([1.0, 2.0, 3.0], [3.0, 6.0, 9.0]), 1.0)
        self.assertIsNone(pearson([1.0, 1.0, 1.0], [2.0, 3.0, 4.0]))

    def test_permutation_control_is_deterministic(self):
        source = [(0.0, 0.0, 0.0), (1.0, 0.0, 0.0), (0.0, 1.0, 0.0)]
        target = [(2.0, 3.0, 4.0), (3.0, 3.0, 4.0), (2.0, 4.0, 4.0)]
        first = permutation_control(source, target, seed=77, iterations=50)
        second = permutation_control(source, target, seed=77, iterations=50)
        self.assertEqual(first, second)
        self.assertEqual(first["correct_name_pairing_translation_residual_rms"], 0.0)


if __name__ == "__main__":
    unittest.main()
