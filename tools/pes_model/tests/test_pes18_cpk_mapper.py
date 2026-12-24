import io
import struct
import unittest

from tools.pes18_cpk_mapper import read_uncompressed_toc_entry, read_value


class CriUtfValueTests(unittest.TestCase):
    def test_all_numeric_types_include_signed_and_float64(self):
        cases = [
            (0, ">B", 250), (1, ">b", -12),
            (2, ">H", 65000), (3, ">h", -1234),
            (4, ">I", 4000000000), (5, ">i", -1234567),
            (6, ">Q", 2**63 + 9), (7, ">q", -(2**40)),
            (8, ">f", 1.25), (9, ">d", 3.141592653589793),
        ]
        for dtype, fmt, expected in cases:
            with self.subTest(dtype=dtype):
                payload = struct.pack(fmt, expected)
                actual, next_pos = read_value(payload, 0, dtype, b"", b"")
                self.assertAlmostEqual(actual, expected)
                self.assertEqual(next_pos, len(payload))

    def test_string_reference_is_bounds_checked(self):
        actual, next_pos = read_value(struct.pack(">I", 3), 0, 10, b"xx" + bytes([0]) + b"Player" + bytes([0]), b"")
        self.assertEqual(actual, "Player")
        self.assertEqual(next_pos, 4)
        with self.assertRaisesRegex(ValueError, "offset out of range"):
            read_value(struct.pack(">I", 99), 0, 10, b"Player" + bytes([0]), b"")

    def test_data_reference_is_bounds_checked(self):
        actual, next_pos = read_value(struct.pack(">II", 2, 3), 0, 11, b"", b"abcdef")
        self.assertEqual(actual, {"offset": 2, "size": 3})
        self.assertEqual(next_pos, 8)
        with self.assertRaisesRegex(ValueError, "outside data area"):
            read_value(struct.pack(">II", 5, 2), 0, 11, b"", b"abcdef")

    def test_constant_data_reference_uses_exact_data_section(self):
        strings = b"Table" + bytes([0]) + b"field" + bytes([0])
        body = bytearray(24)
        body.extend(bytes([0x3B]))  # constant storage, data-reference type
        body.extend(struct.pack(">I", 6))
        body.extend(struct.pack(">II", 8, 4))  # outside the 4-byte data section
        strings_offset = len(body)
        body.extend(strings)
        data_offset = len(body)
        body.extend(b"data")
        rows_offset = len(body)
        header = struct.pack(
            ">4sIIIIIHHI", b"@UTF", len(body), rows_offset,
            strings_offset, data_offset, 0, 1, 0, 0
        )
        with self.assertRaisesRegex(ValueError, "outside data area"):
            from tools.pes18_cpk_mapper import utf_table
            # Offsets are relative to byte 8, so the first 24 bytes of
            # this fixture body represent the remainder of the 32-byte header.
            utf_table(header + body[24:])

    def test_compressed_toc_payload_is_never_returned_as_raw(self):
        source = io.BytesIO(b"head@UTF-compressed-player-index")
        self.assertIsNone(read_uncompressed_toc_entry(
            source, 4, 8, 16, len(source.getvalue()), "PlayerAppearance.bin"
        ))
        # A compressed candidate must not even be read from the archive stream.
        self.assertEqual(source.tell(), 0)

    def test_equal_stored_and_extract_sizes_allow_bounded_raw_read(self):
        source = io.BytesIO(b"headPlayer")
        payload = read_uncompressed_toc_entry(
            source, 4, 6, 6, len(source.getvalue()), "PlayerAppearance.bin"
        )
        self.assertEqual(payload, b"Player")

    def test_raw_toc_payload_rejects_out_of_bounds_and_short_reads(self):
        source = io.BytesIO(b"headPlayer")
        with self.assertRaisesRegex(ValueError, "invalid bounds"):
            read_uncompressed_toc_entry(
                source, 8, 6, 6, len(source.getvalue()), "PlayerAppearance.bin"
            )
        with self.assertRaisesRegex(ValueError, "short read"):
            read_uncompressed_toc_entry(
                source, 4, 8, 8, 20, "PlayerAppearance.bin"
            )

    def test_truncated_numeric_value_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "truncated"):
            read_value(bytes([0]), 0, 5, b"", b"")


if __name__ == "__main__":
    unittest.main()
