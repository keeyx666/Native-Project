import math
import struct
import unittest

from tools.pes_model.pes18_x360_face_gani_key_candidate_crosswalk import (
    BitReader, decode_full_track, packed_quaternion_candidate,
    quaternion_angle_degrees, validate_channel_join, FaceGaniKeyDecodeError,
)

def pack_bits(fields):
    bits = []
    for value, width in fields:
        bits.extend((value >> i) & 1 for i in range(width))
    out = bytearray((len(bits) + 7) // 8)
    for i, bit in enumerate(bits):
        out[i >> 3] |= bit << (i & 7)
    return bytes(out)

class FaceGaniFullKeyTests(unittest.TestCase):
    def test_packed_quaternion_candidate_identity_and_raw_fields(self):
        payload = pack_bits([(0,12),(0,12),(0,12),(0,1),(0,1),(0,1)]) + b"\x00"
        channel = {"type":0,"component_bits":12,"unit_flags":0}
        result = decode_full_track(payload, channel, 8)
        self.assertEqual(result["key_count"], 1)
        raw = result["keys"][0]["raw"]
        self.assertEqual(raw["theta_raw"], 0)
        self.assertEqual(raw["axis_sign_bits"], [0,0,0])
        self.assertAlmostEqual(quaternion_angle_degrees(raw["quaternion_candidate_xyzw"], [0,0,0,1]), 0.0, places=7)

    def test_packed_quaternion_dynamic_frames_and_last_key(self):
        first = [(0,12),(0,12),(0,12),(0,1),(0,1),(0,1)]
        second = [(2048,12),(2048,12),(1024,12),(1,1),(0,1),(1,1)]
        payload = pack_bits(first + [(5,8)] + second + [(0,8)])
        channel = {"type":0,"component_bits":12,"unit_flags":0}
        result = decode_full_track(payload, channel, 20)
        self.assertEqual(result["key_count"], 2)
        self.assertEqual(result["max_tick"], 5)
        self.assertEqual(result["keys"][-1]["frame"], 5)
        self.assertEqual(result["terminal"], "zero_step")

    def test_static_quaternion_ignores_trailing_bytes(self):
        payload = pack_bits([(0,12),(0,12),(0,12),(0,1),(0,1),(0,1)]) + b"\xff"*10
        channel = {"type":0,"component_bits":12,"unit_flags":0x04}
        result = decode_full_track(payload, channel, 20)
        self.assertEqual(result["key_count"], 1)
        self.assertEqual(result["terminal"], "static")

    def test_vector_keys_use_big_endian_half_float(self):
        payload = struct.pack(">3e", 0.125, -0.25, 0.5)
        payload += b"\x07" + struct.pack(">3e", 0.5, 0.25, -1.0) + b"\x00"
        channel = {"type":3,"component_bits":16,"unit_flags":0}
        result = decode_full_track(payload, channel, 20)
        self.assertEqual(result["key_count"], 2)
        self.assertEqual(result["max_tick"], 7)
        self.assertEqual(result["keys"][0]["value"], [0.125,-0.25,0.5])
        self.assertEqual(result["keys"][1]["value"], [0.5,0.25,-1.0])

    def test_vector_static_flag_reads_only_first_key(self):
        payload = struct.pack(">3e", 1.0, 2.0, 3.0) + b"\x02" + struct.pack(">3e", 4.0, 5.0, 6.0)
        result = decode_full_track(payload, {"type":3,"component_bits":16,"unit_flags":0x04}, 4)
        self.assertEqual(result["key_count"], 1)
        self.assertEqual(result["keys"][0]["value"], [1.0,2.0,3.0])

    def test_channel_crosswalk_checks_group_and_type(self):
        mapping = {"frig_unit_index":3,"observed_channel_type_id":0}
        channel = {"index":5,"group":3,"type":0}
        groups = {3:{"segment_count":2}}
        self.assertTrue(validate_channel_join(channel,mapping,groups))
        with self.assertRaises(FaceGaniKeyDecodeError):
            validate_channel_join({**channel,"group":5},mapping,groups)
        with self.assertRaises(FaceGaniKeyDecodeError):
            validate_channel_join({**channel,"type":3},mapping,groups)

    def test_pes_family_fraction_uses_power_of_two_denominator(self):
        payload = pack_bits([(2048,12),(0,12),(0,12),(0,1),(0,1),(0,1)])
        q = packed_quaternion_candidate(BitReader(payload), 12)["quaternion_candidate_xyzw"]
        self.assertAlmostEqual(q[0], 0.0, places=7)
        self.assertAlmostEqual(q[1], 0.0, places=7)
        self.assertAlmostEqual(q[2], math.sqrt(0.5), places=7)
        self.assertAlmostEqual(q[3], math.sqrt(0.5), places=7)

    def test_quaternion_angle_is_sign_invariant(self):
        q = [0.0,0.0,math.sqrt(0.5),math.sqrt(0.5)]
        self.assertAlmostEqual(quaternion_angle_degrees(q,[-v for v in q]),0.0,places=7)

    def test_truncated_packed_key_is_rejected(self):
        with self.assertRaises(FaceGaniKeyDecodeError):
            decode_full_track(b"\x00", {"type":0,"component_bits":12,"unit_flags":0}, 4)

if __name__ == "__main__":
    unittest.main()
