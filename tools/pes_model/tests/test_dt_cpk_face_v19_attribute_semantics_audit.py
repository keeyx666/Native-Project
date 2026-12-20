import sys
import unittest
import struct
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_attribute_semantics_audit import vec3_stats, uv2_stats


class FaceV19AttributeSemanticsTests(unittest.TestCase):
    def test_unit_vec3_stats(self):
        raw = struct.pack(">6f", 1,0,0, 0,1,0)
        result = vec3_stats(raw, 2)
        self.assertLess(result["max_abs_unit_length_error"], 1e-7)

    def test_uv_negative_u_is_preserved(self):
        raw = struct.pack(">4f", -.9,.1, -.1,.9)
        result = uv2_stats(raw, 2)
        self.assertLess(result["u_min"], 0)
        self.assertEqual(result["outside_unit_square_count"], 2)

    def test_reject_nonfinite_vec3(self):
        raw = struct.pack(">3f", float("nan"), 0, 0)
        with self.assertRaisesRegex(ValueError, "non-finite"):
            vec3_stats(raw, 1)


if __name__ == "__main__":
    unittest.main()
