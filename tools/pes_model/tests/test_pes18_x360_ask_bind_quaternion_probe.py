import math
import struct
import unittest

from tools.pes_model.pes18_x360_ask_bind_quaternion_probe import (
    AskQuaternionProbeError, Q_TABLE_START, Q_TABLE_END, parse_quaternion_table,
    quat_from_rotation, quaternion_angle_degrees, rotation_quality,
)

def fixture(quaternion=(0.0, 0.0, 0.0, 1.0)):
    data = bytearray(1827)
    for i in range(27):
        struct.pack_into(">4f", data, Q_TABLE_START + i * 16, *quaternion)
    return bytes(data)

class AskBindQuaternionProbeTests(unittest.TestCase):
    def test_reads_exact_27_big_endian_float4_entries(self):
        report = parse_quaternion_table(fixture())
        self.assertEqual(report["start_offset"], 0x3A0)
        self.assertEqual(report["end_offset_exclusive"], 0x550)
        self.assertEqual(report["entry_count"], 27)
        self.assertEqual(report["rows"][0]["ask_bone_index_candidate"], 2)
        self.assertEqual(report["rows"][0]["ask_bone_name_candidate"], "skf_brow_o_l")
        self.assertEqual(report["rows"][-1]["ask_bone_index_candidate"], 28)
        self.assertEqual(report["rows"][-1]["ask_bone_name_candidate"], "skf_lip_s_l")

    def test_rejects_wrong_ask_size(self):
        with self.assertRaises(AskQuaternionProbeError):
            parse_quaternion_table(fixture()[:-1])

    def test_rejects_non_unit_candidate(self):
        with self.assertRaises(AskQuaternionProbeError):
            parse_quaternion_table(fixture((0.0, 0.0, 0.0, 0.5)))

    def test_rejects_nonfinite_candidate(self):
        with self.assertRaises(AskQuaternionProbeError):
            parse_quaternion_table(fixture((float("nan"), 0.0, 0.0, 1.0)))

    def test_quaternion_comparison_is_sign_invariant(self):
        q = [0.0, 0.0, math.sqrt(0.5), math.sqrt(0.5)]
        self.assertAlmostEqual(quaternion_angle_degrees(q, [-x for x in q]), 0.0, places=8)

    def test_matrix_to_quaternion_xyzw_and_orthogonality(self):
        angle = math.pi / 2.0
        r = [[math.cos(angle), -math.sin(angle), 0.0],
             [math.sin(angle), math.cos(angle), 0.0],
             [0.0, 0.0, 1.0]]
        q = quat_from_rotation(r)
        expected = [0.0, 0.0, math.sqrt(0.5), math.sqrt(0.5)]
        self.assertLess(quaternion_angle_degrees(q, expected), 1e-6)
        error, determinant = rotation_quality(r)
        self.assertLess(error, 1e-12)
        self.assertAlmostEqual(determinant, 1.0, places=12)

if __name__ == "__main__":
    unittest.main()
