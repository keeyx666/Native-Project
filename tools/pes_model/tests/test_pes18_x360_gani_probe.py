import struct
import unittest
from tools.pes_model.pes18_x360_gani_probe import GaniProbeError, MAGIC, parse_gani

def synthetic_gani() -> bytes:
    data = bytearray(0xBC)
    struct.pack_into(">III", data, 0, MAGIC, 0x20, len(data))
    data[0x50:0x56] = b"MOTION"
    struct.pack_into(">I", data, 0x90, 1)
    struct.pack_into(">I", data, 0x9C, 30)
    struct.pack_into(">b", data, 0xA0, 5)
    struct.pack_into(">I", data, 0xA4, 24)
    struct.pack_into(">I", data, 0xA8, 0x11223344)
    data[0xAC] = 1
    struct.pack_into(">IhBB", data, 0xB0, 8, 0, 1, 32)
    struct.pack_into("<f", data, 0xB8, 0.25)
    return bytes(data)

class X360GaniProbeTests(unittest.TestCase):
    def test_parses_bounded_track_and_float_channel(self):
        result = parse_gani(synthetic_gani(), "direct-dt13-test.gani")
        self.assertEqual(result["motion"]["track_group_count"], 1)
        self.assertEqual(result["motion"]["channel_count"], 1)
        self.assertEqual(result["summary"]["channel_type_counts"], {"FLOAT": 1})
        self.assertEqual(result["channels"][0]["key_count"], 1)
        self.assertEqual(result["scope"]["asset_family"], "unclassified_gani_payload")
        self.assertFalse(result["summary"]["face_rig_mapped"])

    def test_rejects_declared_size_mismatch(self):
        data = bytearray(synthetic_gani())
        struct.pack_into(">I", data, 8, len(data) - 1)
        with self.assertRaises(GaniProbeError):
            parse_gani(bytes(data), "bad.gani")

    def test_rejects_missing_motion_marker(self):
        data = bytearray(synthetic_gani())
        data[0x50:0x56] = b"XXXXXX"
        with self.assertRaises(GaniProbeError):
            parse_gani(bytes(data), "bad.gani")

if __name__ == "__main__":
    unittest.main()
