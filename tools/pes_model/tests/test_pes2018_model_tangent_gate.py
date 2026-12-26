import unittest
from tools.pes_model.pes2018_model_structarray_probe import validate_vector_magnitudes

class TangentGateTests(unittest.TestCase):
    def test_allow_nonunit_only_for_tangent_field(self):
        validate_vector_magnitudes(16, [0.6, 0.7, 1.4], allow_nonunit_tangents=True)
    def test_default_tangent_gate_stays_strict(self):
        with self.assertRaisesRegex(ValueError, "non-unit"):
            validate_vector_magnitudes(16, [0.6])
    def test_normal_gate_stays_strict_even_when_tangent_override_is_on(self):
        with self.assertRaisesRegex(ValueError, "non-unit"):
            validate_vector_magnitudes(3, [0.6], allow_nonunit_tangents=True)
    def test_nonfinite_tangent_is_rejected_even_with_override(self):
        with self.assertRaisesRegex(ValueError, "non-finite"):
            validate_vector_magnitudes(16, [float("nan")], allow_nonunit_tangents=True)

if __name__ == "__main__":
    unittest.main(verbosity=2)
