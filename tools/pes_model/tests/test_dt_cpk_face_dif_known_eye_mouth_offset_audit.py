import base64
import pathlib
import struct
import sys
import unittest
import zlib

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from dt_cpk_face_dif_known_eye_mouth_offset_audit import (
    decode_face_xml,
    inspect_dif,
    inspect_xml,
)


def sample_dif() -> bytes:
    data = bytearray(960)
    data[0:4] = b"FACE"
    struct.pack_into(">I", data, 4, 5)
    struct.pack_into(">3f", data, 0x08, 1.05, 1.05, 1.05)
    struct.pack_into(">3f", data, 0x3C, 0.001, -0.002, 0.003)
    for index in range(33):
        struct.pack_into(">3fI", data, 0xF0 + index * 16,
                         index / 1000.0, -index / 2000.0, index / 3000.0, 0)
    return bytes(data)


def wrap_xml(payload: bytes) -> bytes:
    compressed = zlib.compress(payload)
    return (b"\x01\x10\x01WESYS" +
            struct.pack(">II", len(compressed), len(payload)) + compressed)


def xml_with_dif(dif: bytes) -> bytes:
    encoded = base64.b64encode(dif).decode("ascii")
    xml = f"<face><dif>{encoded}</dif></face>".encode("utf-8")
    return wrap_xml(xml)


class FaceDifKnownOffsetsTests(unittest.TestCase):
    def test_eye_offsets_are_record_slots_six_and_seven(self):
        result = inspect_dif(sample_dif())
        crosswalk = result["eye_offset_to_record_crosswalk"]
        self.assertEqual(crosswalk["right_eye"]["record_index"], 6)
        self.assertEqual(crosswalk["left_eye"]["record_index"], 7)
        for actual, expected in zip(
            result["fields"]["right_eye_position_candidate"]["big_endian_float32"],
            [0.006, -0.003, 0.002],
        ):
            self.assertAlmostEqual(actual, expected, places=7)
        for actual, expected in zip(
            result["fields"]["left_eye_position_candidate"]["big_endian_float32"],
            [0.007, -0.0035, 7 / 3000],
        ):
            self.assertAlmostEqual(actual, expected, places=7)

    def test_rejects_wrong_dif_version(self):
        data = bytearray(sample_dif())
        struct.pack_into(">I", data, 4, 4)
        with self.assertRaisesRegex(ValueError, "unsupported DIF version"):
            inspect_dif(bytes(data))

    def test_rejects_nonzero_record_tail(self):
        data = bytearray(sample_dif())
        struct.pack_into(">I", data, 0xF0 + 3 * 16 + 12, 1)
        with self.assertRaisesRegex(ValueError, "invalid repeated DIF record"):
            inspect_dif(bytes(data))

    def test_xml_wrapper_and_dif_pair(self):
        raw = xml_with_dif(sample_dif())
        decoded = decode_face_xml(raw)
        self.assertIn(b"<face>", decoded)
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            path = pathlib.Path(tmp) / "face.xml"
            path.write_bytes(raw)
            result = inspect_xml(path)
            self.assertEqual(result["player_id"], pathlib.Path(tmp).name)
            self.assertEqual(result["repeated_record_count"], 33)


if __name__ == "__main__":
    unittest.main()
