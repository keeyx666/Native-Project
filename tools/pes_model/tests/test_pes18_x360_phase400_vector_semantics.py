import importlib.util
import struct
import unittest
from pathlib import Path

MODULE_PATH = Path(__file__).resolve().parents[1] / "pes18_x360_phase400_vector_semantics.py"
spec = importlib.util.spec_from_file_location("phase400_vector_semantics", MODULE_PATH)
module = importlib.util.module_from_spec(spec)
assert spec and spec.loader
spec.loader.exec_module(module)


def payload(values, endian=">"):
    return struct.pack(endian + "3e", *values)


class Phase400VectorSemanticsTests(unittest.TestCase):
    def test_big_endian_ieee_half_candidate(self):
        self.assertEqual(module.read_vector(payload((.125, -.25, .5)), 0, 3, 16, "ieee_half_be"),
                         (.125, -.25, .5))

    def test_little_endian_is_separate_candidate(self):
        self.assertEqual(module.read_vector(payload((.125, -.25, .5), "<"), 0, 3, 16, "ieee_half_le"),
                         (.125, -.25, .5))

    def test_animhalf_is_not_silently_scaled_to_metres(self):
        self.assertEqual(module.anim_half(0x3C00), 128.0)

    def test_dynamic_stream_keeps_one_terminal_bracket(self):
        data = payload((0, .25, -.25)) + b"\x05" + payload((.5, -.5, 1)) + b"\x07" + payload((1, 1, 1))
        result = module.decode_stream(data, segment_type=3, bits=16, is_static=False,
                                      frame_count=1, ticks_per_frame=4, encoding="ieee_half_be")
        self.assertEqual((result["key_count"], result["last_tick"]), (2, 5))
        self.assertEqual(result["terminal"], "terminal_bracket_after_candidate_clip_end")
        self.assertGreater(result["trailing_bytes_after_decode"], 0)

    def test_candidate_pad_after_delta_is_explicit(self):
        data = payload((0, .25, -.25)) + b"\x05\xaa" + payload((.5, -.5, 1))
        result = module.decode_stream(data, segment_type=3, bits=16, is_static=False,
                                      frame_count=1, ticks_per_frame=4, encoding="ieee_half_be",
                                      layout="pad_after_delta")
        self.assertEqual(result["last_value"], [.5, -.5, 1.0])

    def test_candidate_pad_before_delta_is_explicit(self):
        data = payload((0, .25, -.25)) + b"\xaa\x05" + payload((.5, -.5, 1))
        result = module.decode_stream(data, segment_type=3, bits=16, is_static=False,
                                      frame_count=1, ticks_per_frame=4, encoding="ieee_half_be",
                                      layout="pad_before_delta")
        self.assertEqual(result["last_value"], [.5, -.5, 1.0])

    def test_clip_end_without_bracket(self):
        data = payload((0, .25, -.25)) + b"\x04" + payload((.5, -.5, 1))
        result = module.decode_stream(data, segment_type=6, bits=16, is_static=False,
                                      frame_count=1, ticks_per_frame=4, encoding="ieee_half_be")
        self.assertEqual((result["key_count"], result["last_tick"]), (2, 4))
        self.assertEqual(result["terminal"], "clip_end_reached")

    def test_static_stream_ignores_trailing_bytes(self):
        data = payload((.125, -.25, .5)) + b"\xff" * 8
        result = module.decode_stream(data, segment_type=3, bits=16, is_static=True,
                                      frame_count=12, ticks_per_frame=96, encoding="ieee_half_be")
        self.assertEqual(result["key_count"], 1)
        self.assertEqual(result["trailing_bytes_after_decode"], 8)

    def test_summary_counts_nonfinite_values(self):
        summary = module.summarise([.25, float("inf"), float("nan"), 2])
        self.assertEqual((summary["component_count"], summary["finite_count"],
                          summary["nonfinite_count"]), (4, 2, 2))

    def test_nonfinite_values_are_not_hidden(self):
        result = module.decode_stream(bytes.fromhex("7c0000000000"), segment_type=3, bits=16,
                                      is_static=True, frame_count=1, ticks_per_frame=96,
                                      encoding="ieee_half_be")
        self.assertEqual(result["nonfinite_count"], 1)


if __name__ == "__main__":
    unittest.main()
