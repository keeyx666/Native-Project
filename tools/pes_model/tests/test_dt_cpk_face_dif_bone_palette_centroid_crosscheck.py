import struct
import unittest
import zlib
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from dt_cpk_face_dif_bone_palette_centroid_crosscheck import decode_wesys, pearson, rms


def wrapped(payload: bytes) -> bytes:
    compressed = zlib.compress(payload)
    return (b"\x01\x10\x01WESYS" +
            struct.pack(">II", len(compressed), len(payload)) + compressed)


class FaceDifBonePaletteCentroidTests(unittest.TestCase):
    def test_decode_wesys_xml_and_model_signatures(self):
        payload = b"FACE payload"
        raw = wrapped(payload)
        self.assertEqual(decode_wesys(raw, model=False), payload)
        self.assertEqual(decode_wesys(raw, model=True), payload)

    def test_decode_wesys_rejects_truncated_stream(self):
        raw = bytearray(wrapped(b"FACE payload")[:-2])
        struct.pack_into(">I", raw, 8, len(raw) - 16)
        with self.assertRaisesRegex(ValueError, "incomplete"):
            decode_wesys(bytes(raw), model=False)

    def test_pearson_positive_and_constant_control(self):
        self.assertAlmostEqual(pearson([1.0, 2.0, 3.0], [2.0, 4.0, 6.0]), 1.0)
        self.assertIsNone(pearson([1.0, 1.0, 1.0], [2.0, 3.0, 4.0]))

    def test_rms_identical_and_separated_vectors(self):
        a = [(1.0, 2.0, 3.0), (4.0, 5.0, 6.0)]
        self.assertAlmostEqual(rms(a, a), 0.0)
        b = [(2.0, 2.0, 3.0), (4.0, 5.0, 6.0)]
        self.assertAlmostEqual(rms(a, b), (1.0 / 6.0) ** 0.5)


if __name__ == "__main__":
    unittest.main()
