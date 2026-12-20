import sys
import unittest
import struct
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_skin_group_audit import validate_influences


class FaceV19SkinGroupAuditTests(unittest.TestCase):
    def test_active_indices_resolve_inside_group(self):
        indices = bytes([0, 1, 0, 0] * 2)
        weights = struct.pack(">8f", .5, .5, 0, 0, .25, .75, 0, 0)
        result = validate_influences(indices, weights, 2, 2)
        self.assertTrue(result["active_indices_within_group"])
        self.assertEqual(result["active_influence_lanes"], 4)

    def test_reject_active_index_equal_to_group_size(self):
        indices = bytes([0, 2, 0, 0])
        weights = struct.pack(">4f", .5, .5, 0, 0)
        with self.assertRaisesRegex(ValueError, "outside local group"):
            validate_influences(indices, weights, 1, 2)

    def test_reject_weight_sum_outside_tolerance(self):
        indices = bytes([0, 0, 0, 0])
        weights = struct.pack(">4f", .2, .2, .2, .2)
        with self.assertRaisesRegex(ValueError, "do not sum to one"):
            validate_influences(indices, weights, 1, 2)

    def test_reject_negative_weight(self):
        indices = bytes([0, 0, 0, 0])
        weights = struct.pack(">4f", 1.1, -.1, 0, 0)
        with self.assertRaisesRegex(ValueError, "invalid skin weights"):
            validate_influences(indices, weights, 1, 2)


if __name__ == "__main__":
    unittest.main()
