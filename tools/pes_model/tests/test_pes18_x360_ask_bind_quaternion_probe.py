import math
import struct
import unittest

from tools.pes_model.pes18_x360_ask_bind_quaternion_probe import (
    AskQuaternionProbeError, Q_TABLE_START, Q_TABLE_END, parse_quaternion_table,
    quat_from_rotation, quaternion_angle_degrees, rotation_quality,
    compare_table_to_root, best_parent_rotation_candidates,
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


    def test_root_relative_crosscheck_and_parent_search_are_explicit_candidates(self):
        identity = [1.0,0.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,0.0,1.0,0.0]
        globals_by_name = {"sk_head": identity, "skf_brow_o_l": identity}
        ask = {"bones": [{"index": 2, "name": "skf_brow_o_l"}]}
        table = {"rows": [{
            "ask_bone_index_candidate": 2,
            "ask_bone_name_candidate": "skf_brow_o_l",
            "xyzw": [0.0,0.0,0.0,1.0],
        }]}
        report = compare_table_to_root(table, ask, globals_by_name, "sk_head")
        self.assertEqual(report["matches"], 1)
        self.assertEqual(report["reference_root"], "sk_head")
        candidates = best_parent_rotation_candidates(table, globals_by_name)
        self.assertEqual(candidates[0]["best_parent_candidate"], "sk_head")
        self.assertAlmostEqual(candidates[0]["best_angular_error_degrees"], 0.0, places=8)
        self.assertIn("does not establish runtime parent semantics", candidates[0]["interpretation"])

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
