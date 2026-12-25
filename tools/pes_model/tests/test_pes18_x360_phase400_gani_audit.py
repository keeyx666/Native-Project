import importlib.util
import struct
import unittest
from pathlib import Path

MODULE_PATH = Path(__file__).resolve().parents[1] / "pes18_x360_phase400_gani_audit.py"
spec = importlib.util.spec_from_file_location("phase400_gani_audit", MODULE_PATH)
module = importlib.util.module_from_spec(spec)
assert spec and spec.loader
spec.loader.exec_module(module)


def pack_bits(fields):
    bits = []
    for value, count in fields:
        bits.extend((value >> i) & 1 for i in range(count))
    payload = bytearray((len(bits) + 7) // 8)
    for i, bit in enumerate(bits):
        payload[i >> 3] |= bit << (i & 7)
    return bytes(payload)


def synthetic_gani(flags=0x01, segment_type=0, component_bits=12, payload=None):
    node_offset = 0x20
    motion = node_offset + 0x70
    table = motion + 20
    group = table + 4
    descriptor = group + 8
    data_start = descriptor + 8
    if payload is None:
        if segment_type in (0, 5):
            payload = pack_bits([(0, component_bits)] * 3 + [(0, 1)] * 3)
        else:
            payload = struct.pack(">3e", 0.0, 0.0, 0.0)
    data = bytearray(data_start + len(payload))
    struct.pack_into(">III", data, 0, 0x0BFCA2D2, node_offset, len(data))
    struct.pack_into(">II4sI", data, motion, 1, 1, b"\x01\x00\x00\x01", 4)
    data[motion + 16:motion + 20] = bytes.fromhex("0a000000")
    struct.pack_into(">I", data, table, group - motion)
    struct.pack_into(">IBBH", data, group, 0x12345678, 1, flags, 0)
    struct.pack_into(">IhBB", data, descriptor, data_start - descriptor, 0, segment_type, component_bits)
    data[data_start:] = payload
    return bytes(data)


class Phase400GaniAuditTests(unittest.TestCase):
    def test_static_quaternion_reads_one_raw_key_only(self):
        first = pack_bits([(7, 12), (3, 12), (4, 12), (1, 1), (0, 1), (1, 1)])
        parsed = module.parse_gani_bytes(synthetic_gani(0x05, 0, 12, first + b"\xff" * 8))
        ch = parsed["channels"][0]
        self.assertEqual(ch["key_count"], 1)
        self.assertTrue(ch["static"])
        self.assertEqual(ch["first_raw_value"]["axis_y_raw"], 3)
        self.assertEqual(ch["first_raw_value"]["axis_z_raw"], 4)
        self.assertEqual(ch["first_raw_value"]["axis_sign_bits"], [1, 0, 1])

    def test_quaternion_fields_are_preserved_without_xyz_assumption(self):
        packed = pack_bits([(11, 12), (20, 12), (30, 12), (0, 1), (1, 1), (0, 1)])
        ch = module.parse_gani_bytes(synthetic_gani(payload=packed))["channels"][0]
        self.assertEqual(ch["first_raw_value"]["theta_raw"], 11)
        self.assertEqual(ch["first_raw_value"]["axis_y_raw"], 20)
        self.assertEqual(ch["first_raw_value"]["axis_z_raw"], 30)
        self.assertEqual(ch["first_raw_value"]["axis_sign_bits"], [0, 1, 0])

    def test_static_vector_is_read_as_big_endian_half_candidate(self):
        payload = struct.pack(">3e", 0.125, -0.25, 0.5) + b"\x00" * 6
        ch = module.parse_gani_bytes(synthetic_gani(0x05, 3, 16, payload))["channels"][0]
        self.assertEqual(ch["key_count"], 1)
        self.assertEqual(ch["first_raw_value"], (0.125, -0.25, 0.5))

    def test_dynamic_quaternion_delta_time_accumulates(self):
        first = [(1, 12), (2, 12), (3, 12), (0, 1), (1, 1), (0, 1)]
        second = [(4, 12), (5, 12), (6, 12), (1, 1), (0, 1), (1, 1)]
        payload = pack_bits(first + [(5, 8)] + second + [(0, 8)])
        ch = module.parse_gani_bytes(synthetic_gani(payload=payload))["channels"][0]
        self.assertEqual(ch["key_count"], 2)
        self.assertEqual(ch["max_tick"], 5)
        self.assertEqual(ch["terminal"], "zero_step")

    def test_dynamic_vector_delta_time_accumulates(self):
        payload = struct.pack(">3e", 0.0, 0.25, -0.25)
        payload += b"\x07" + struct.pack(">3e", 0.5, -0.5, 1.0) + b"\x00"
        ch = module.parse_gani_bytes(synthetic_gani(0x01, 3, 16, payload))["channels"][0]
        self.assertEqual(ch["key_count"], 2)
        self.assertEqual(ch["max_tick"], 7)
        self.assertEqual(ch["terminal"], "zero_step")

    def test_declared_size_must_match_exact_physical_size(self):
        data = bytearray(synthetic_gani())
        struct.pack_into(">I", data, 8, len(data) - 1)
        with self.assertRaisesRegex(module.GaniAuditError, "does not match physical file"):
            module.parse_gani_bytes(bytes(data))

    def test_unknown_unit_flags_are_rejected(self):
        with self.assertRaisesRegex(module.GaniAuditError, "unknown unit flags"):
            module.parse_gani_bytes(synthetic_gani(0x09))

    def test_unknown_next_entry_offset_is_rejected(self):
        data = bytearray(synthetic_gani())
        descriptor = 0x20 + 0x70 + 20 + 4 + 8
        data[descriptor + 6] = 0x70
        with self.assertRaisesRegex(module.GaniAuditError, "NextEntryOffset"):
            module.parse_gani_bytes(bytes(data))

    def test_header_channel_count_must_match_descriptors(self):
        data = bytearray(synthetic_gani())
        motion = 0x20 + 0x70
        struct.pack_into(">I", data, motion + 4, 2)
        with self.assertRaisesRegex(module.GaniAuditError, "channel count"):
            module.parse_gani_bytes(bytes(data))


if __name__ == "__main__":
    unittest.main()
