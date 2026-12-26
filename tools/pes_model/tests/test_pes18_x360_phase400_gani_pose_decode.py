import unittest

from tools.pes_model.pes18_x360_phase400_gani_pose_decode import (
    Word16BEBitReader,
    decode_quaternion_track,
    decode_vector_track,
    dequantize_quaternion,
    quaternion_angle_degrees,
)


def pack_word16be_bits(fields):
    bits = []
    for value, count in fields:
        bits.extend((value >> index) & 1 for index in range(count))
    out = bytearray()
    for start in range(0, len(bits), 16):
        word = sum(bit << index for index, bit in enumerate(bits[start:start + 16]))
        out.extend(word.to_bytes(2, "big"))
    return bytes(out)


class Word16BEQuaternionTests(unittest.TestCase):
    def test_reader_lsb_inside_be16(self):
        reader = Word16BEBitReader(pack_word16be_bits([(0x123, 12), (0xA, 4)]))
        self.assertEqual(reader.read(12), 0x123)
        self.assertEqual(reader.read(4), 0xA)

    def test_nm_driver_reference_is_120_degrees(self):
        q = dequantize_quaternion((2730, 1365, 1365), (0, 0, 1), 12)
        self.assertAlmostEqual(quaternion_angle_degrees(q), 120.0, places=5)
        for actual, expected in zip(q, (0.5, 0.5, -0.5, 0.5)):
            self.assertAlmostEqual(actual, expected, places=5)

    def test_dynamic_deltas_reach_frame_count(self):
        key0 = [(151, 12), (0, 12), (0, 12), (0, 1), (0, 1), (1, 1)]
        key1 = [(23, 12), (0, 12), (0, 12), (0, 1), (0, 1), (0, 1)]
        payload = pack_word16be_bits(key0 + [(3, 8)] + key1 + [(3, 8)] + key1)
        decoded = decode_quaternion_track(payload, 12, static=False, frame_count=6)
        self.assertEqual(decoded["frames"], [0, 3, 6])
        self.assertLess(decoded["max_norm_error"], 1e-6)

    def test_static_track_ignores_padding(self):
        key = [(34, 12), (0, 12), (0, 12), (0, 1), (0, 1), (0, 1)]
        decoded = decode_quaternion_track(
            pack_word16be_bits(key) + b"\xff" * 8, 12, static=True, frame_count=60
        )
        self.assertEqual(decoded["frames"], [0])

    def test_zero_delta_before_frame_count_rejected(self):
        key = [(1, 12), (0, 12), (0, 12), (0, 1), (0, 1), (0, 1)]
        with self.assertRaisesRegex(ValueError, "zero quaternion delta"):
            decode_quaternion_track(pack_word16be_bits(key + [(0, 8)]), 12, static=False, frame_count=8)

    def test_key_after_frame_count_rejected(self):
        key = [(1, 12), (0, 12), (0, 12), (0, 1), (0, 1), (0, 1)]
        payload = pack_word16be_bits(key + [(9, 8)] + key)
        with self.assertRaisesRegex(ValueError, "exceeds frameCount"):
            decode_quaternion_track(payload, 12, static=False, frame_count=8)


class Word16BEVectorTests(unittest.TestCase):
    def test_static_vector3_uses_be_half_components(self):
        key = [(0x3000, 16), (0xB400, 16), (0x3800, 16)]
        decoded = decode_vector_track(
            pack_word16be_bits(key) + b"\xff" * 8,
            16,
            static=True,
            frame_count=60,
        )
        self.assertEqual(decoded["frames"], [0])
        self.assertEqual(decoded["vectors_xyz_source_units"], [[0.125, -0.25, 0.5]])

    def test_dynamic_vector_delta_is_read_from_same_word16_bitstream(self):
        k0 = [(0x3000, 16), (0xB400, 16), (0x3800, 16)]
        k1 = [(0x3400, 16), (0xB800, 16), (0x3C00, 16)]
        k2 = [(0x3800, 16), (0xBC00, 16), (0x4000, 16)]
        payload = pack_word16be_bits(k0 + [(3, 8)] + k1 + [(3, 8)] + k2)
        decoded = decode_vector_track(payload, 16, static=False, frame_count=6)
        self.assertEqual(decoded["frames"], [0, 3, 6])
        self.assertEqual(
            decoded["vectors_xyz_source_units"],
            [[0.125, -0.25, 0.5], [0.25, -0.5, 1.0], [0.5, -1.0, 2.0]],
        )

    def test_dynamic_vector_delta_overrun_rejected(self):
        key = [(0x3000, 16), (0xB400, 16), (0x3800, 16)]
        payload = pack_word16be_bits(key + [(5, 8)] + key)
        with self.assertRaisesRegex(ValueError, "exceeds frameCount"):
            decode_vector_track(payload, 16, static=False, frame_count=4)

    def test_zero_vector_delta_rejected(self):
        key = [(0x3000, 16), (0xB400, 16), (0x3800, 16)]
        with self.assertRaisesRegex(ValueError, "zero Vector3 delta"):
            decode_vector_track(pack_word16be_bits(key + [(0, 8)]), 16, static=False, frame_count=4)

    def test_nonfinite_vector_component_rejected(self):
        key = [(0x7C00, 16), (0xB400, 16), (0x3800, 16)]
        with self.assertRaisesRegex(ValueError, "non-finite Vector3"):
            decode_vector_track(pack_word16be_bits(key), 16, static=True, frame_count=1)


if __name__ == "__main__":
    unittest.main(verbosity=2)
