import struct
import unittest
from tools.pes_model.pes18_x360_gani_probe import GaniProbeError, MAGIC, parse_gani


def synthetic_gani(channel_type=1, value_size=32, payload=None) -> bytes:
    if payload is None:
        payload = struct.pack("<f", 0.25)
    data = bytearray(0xB8 + len(payload))
    struct.pack_into(">III", data, 0, MAGIC, 0x20, len(data))
    data[0x50:0x56] = b"MOTION"
    struct.pack_into(">I", data, 0x90, 1)
    struct.pack_into(">I", data, 0x9C, 30)
    struct.pack_into(">b", data, 0xA0, 5)
    struct.pack_into(">I", data, 0xA4, 24)
    struct.pack_into(">I", data, 0xA8, 0x11223344)
    data[0xAC] = 1
    struct.pack_into(">IhBB", data, 0xB0, 8, 0, channel_type, value_size)
    data[0xB8:] = payload
    return bytes(data)


class X360GaniProbeTests(unittest.TestCase):
    def test_parses_bounded_track_and_float_channel(self):
        result = parse_gani(synthetic_gani(), "direct-dt13-test.gani")
        self.assertEqual(result["motion"]["track_group_count"], 1)
        self.assertEqual(result["motion"]["channel_count"], 1)
        self.assertEqual(result["summary"]["channel_type_counts"], {"FLOAT": 1})
        self.assertEqual(result["channels"][0]["key_count"], 1)
        self.assertEqual(result["channels"][0]["terminal_form"], "static_single_key")
        self.assertEqual(result["channels"][0]["keys"][0]["value"], [0.25])
        self.assertEqual(result["channels"][0]["keys"][0]["component_status"], ["finite"])
        self.assertEqual(result["channels"][0]["keys"][0]["component_raw_hex"], ["0000803e"])
        self.assertEqual(result["scope"]["asset_family"], "unclassified_gani_payload")
        self.assertFalse(result["summary"]["face_rig_mapped"])

    def test_preserves_exact_fd36_half_float_marker_as_null_with_raw_provenance(self):
        result = parse_gani(
            synthetic_gani(3, 16, bytes.fromhex("003c36fd003c")),
            "Animations/Add/add_ago_open.gani",
        )
        channel = result["channels"][0]
        key = channel["keys"][0]
        self.assertEqual(key["value"], [1.0, None, 1.0])
        self.assertEqual(key["component_status"],
                         ["finite", "non_finite_preserved", "finite"])
        self.assertEqual(key["component_raw_hex"], ["003c", "36fd", "003c"])
        self.assertEqual(key["component_raw_bits_hex"], ["0x3C00", "0xFD36", "0x3C00"])
        self.assertEqual(key["component_data_offsets"], [0xB8, 0xBA, 0xBC])
        self.assertEqual(result["summary"]["preserved_non_finite_component_count"], 1)
        self.assertEqual(result["summary"]["preserved_non_finite_raw_marker_counts"],
                         {"0xFD36": 1})

    def test_preserves_other_half_float_nan_with_exact_raw_provenance(self):
        result = parse_gani(
            synthetic_gani(3, 16, bytes.fromhex("003c007e003c")),
            "another-half-nan.gani",
        )
        key = result["channels"][0]["keys"][0]
        self.assertEqual(key["value"], [1.0, None, 1.0])
        self.assertEqual(key["component_status"][1], "non_finite_preserved")
        self.assertEqual(key["component_raw_hex"][1], "007e")
        self.assertEqual(key["component_raw_bits_hex"][1], "0x7E00")
        self.assertEqual(key["component_data_offsets"][1], 0xBA)
        self.assertEqual(result["summary"]["preserved_non_finite_raw_marker_counts"],
                         {"0x7E00": 1})

    def test_one_packed_quaternion_does_not_treat_alignment_bits_as_zero_delta(self):
        result = parse_gani(
            synthetic_gani(0, 12, bytes(6)),
            "single-packed-quaternion.gani",
        )
        channel = result["channels"][0]
        self.assertEqual(channel["key_count"], 1)
        self.assertEqual(channel["terminal_form"], "static_single_key")

    def test_short_zero_tail_after_vector_key_is_padding_not_delta(self):
        result = parse_gani(
            synthetic_gani(3, 16, bytes.fromhex("003c003c003c00")),
            "short-zero-tail.gani",
        )
        channel = result["channels"][0]
        self.assertEqual(channel["key_count"], 1)
        self.assertEqual(channel["terminal_form"], "static_single_key")

    def test_one_key_zero_delta_with_full_zero_vector_tail_is_static(self):
        result = parse_gani(
            synthetic_gani(3, 16, bytes.fromhex("003c003c003c00000000000000")),
            "one-key-zero-vector-tail.gani",
        )
        channel = result["channels"][0]
        self.assertEqual(channel["key_count"], 1)
        self.assertEqual(channel["terminal_form"], "static_single_key")
        key = channel["keys"][0]
        self.assertEqual(key["value"], [1.0, 1.0, 1.0])
        self.assertEqual(key["component_raw_hex"], ["003c", "003c", "003c"])

    def test_short_zero_tail_after_animated_vector_is_payload_boundary(self):
        result = parse_gani(
            synthetic_gani(3, 16, bytes.fromhex("003c003c003c0500400040004000")),
            "animated-short-zero-tail.gani",
        )
        channel = result["channels"][0]
        self.assertEqual(channel["key_count"], 2)
        self.assertEqual(channel["terminal_form"], "payload_boundary")

    def test_decodes_tick_deltas_and_stops_after_terminal_bracket(self):
        payload = bytes.fromhex(
            "003c003c003c5a0040004000400a00420042004205004400440044"
        )
        data = bytearray(synthetic_gani(3, 16, payload))
        struct.pack_into(">I", data, 0x9C, 1)
        result = parse_gani(bytes(data), "tick-domain-test.gani")
        channel = result["channels"][0]
        self.assertEqual(channel["key_count"], 3)
        self.assertEqual([key["frame"] for key in channel["keys"]], [0, 90, 100])
        self.assertEqual(channel["keys"][-1]["value"], [3.0, 3.0, 3.0])
        self.assertEqual(result["motion"]["key_timebase_ticks_per_frame_candidate"], 96)
        self.assertEqual(channel["keys"][-1]["frame"] - 96, 4)

    def test_rejects_float32_nan_even_when_low_half_looks_like_fd36(self):
        payload = struct.pack("<f", float("nan"))
        with self.assertRaisesRegex(GaniProbeError, "non-finite float32 scalar"):
            parse_gani(synthetic_gani(1, 32, payload), "float32-nan.gani")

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
