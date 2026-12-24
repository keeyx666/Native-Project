import struct
import unittest

from tools.pes_model.crilayla import CrilaylaError, decompress_crilayla, extract_cpk_payload


def make_literal_payload(body: bytes, original_header: bytes) -> bytes:
    assert len(original_header) == 0x100
    bits = []
    for value in reversed(body):
        bits.append(0)
        bits.extend((value >> bit) & 1 for bit in range(7, -1, -1))
    chunks = []
    for i in range(0, len(bits), 8):
        part = bits[i:i + 8]
        value = 0
        for bit in part:
            value = (value << 1) | bit
        value <<= 8 - len(part)
        chunks.append(value)
    stream = bytes(reversed(chunks))
    return b"CRILAYLA" + struct.pack("<II", len(body), len(stream)) + stream + original_header


def make_mixed_payload(tokens, body_size: int, original_header: bytes) -> bytes:
    assert len(original_header) == 0x100
    bits = []
    for token in tokens:
        if token[0] == "literal":
            value = token[1]
            bits.append(0)
            bits.extend((value >> bit) & 1 for bit in range(7, -1, -1))
        elif token[0] == "backref":
            distance, length = token[1], token[2]
            bits.append(1)
            offset = distance - 3
            bits.extend((offset >> bit) & 1 for bit in range(12, -1, -1))
            extra = length - 3
            assert 0 <= extra < 3
            bits.extend((extra >> bit) & 1 for bit in (1, 0))
        else:
            raise AssertionError(token)
    chunks = []
    for i in range(0, len(bits), 8):
        part = bits[i:i + 8]
        value = 0
        for bit in part:
            value = (value << 1) | bit
        value <<= 8 - len(part)
        chunks.append(value)
    stream = bytes(reversed(chunks))
    return b"CRILAYLA" + struct.pack("<II", body_size, len(stream)) + stream + original_header


class CrilaylaTests(unittest.TestCase):
    def test_decompresses_literal_only_payload_and_restores_original_header(self):
        body = b"Player database sample"
        header = bytes((i * 7) & 255 for i in range(0x100))
        encoded = make_literal_payload(body, header)
        decoded = decompress_crilayla(encoded, expected_size=len(body) + 0x100)
        self.assertEqual(decoded[:0x100], header)
        self.assertEqual(decoded[0x100:], body)

    def test_decodes_backreference_after_three_literals(self):
        header = bytes([0xA5]) * 0x100
        encoded = make_mixed_payload(
            [
                ("literal", ord("A")),
                ("literal", ord("A")),
                ("literal", ord("A")),
                ("backref", 3, 3),
            ],
            6,
            header,
        )
        decoded = decompress_crilayla(encoded, expected_size=0x106)
        self.assertEqual(decoded[:0x100], header)
        self.assertEqual(decoded[0x100:], b"AAAAAA")

    def test_raw_cpk_entry_respects_output_cap(self):
        with self.assertRaisesRegex(CrilaylaError, "output exceeds configured limit"):
            extract_cpk_payload(b"1234", stored_size=4, extract_size=4, max_output_size=3)

    def test_raw_cpk_entry_is_passed_through_only_when_sizes_match(self):
        payload = b"RAW DATA"
        result, method = extract_cpk_payload(
            payload, stored_size=len(payload), extract_size=len(payload)
        )
        self.assertEqual((result, method), (payload, "raw"))

    def test_rejects_non_crilayla_compressed_entry(self):
        with self.assertRaisesRegex(CrilaylaError, "not CRILAYLA"):
            extract_cpk_payload(b"NOTCRYPT", stored_size=8, extract_size=100)

    def test_rejects_extract_size_mismatch(self):
        encoded = make_literal_payload(b"ABC", bytes(0x100))
        with self.assertRaisesRegex(CrilaylaError, "size mismatch"):
            decompress_crilayla(encoded, expected_size=0x104)

    def test_rejects_invalid_header_offset(self):
        encoded = bytearray(make_literal_payload(b"ABC", bytes(0x100)))
        struct.pack_into("<I", encoded, 12, 0)
        with self.assertRaisesRegex(CrilaylaError, "header offset"):
            decompress_crilayla(bytes(encoded))

    def test_rejects_output_over_configured_limit(self):
        encoded = make_literal_payload(b"ABC", bytes(0x100))
        with self.assertRaisesRegex(CrilaylaError, "configured limit"):
            decompress_crilayla(encoded, max_output_size=0x101)

    def test_rejects_truncated_literal_stream(self):
        encoded = make_literal_payload(b"A", bytes(0x100))
        broken = encoded[:0x10] + encoded[0x11:]
        with self.assertRaises(CrilaylaError):
            decompress_crilayla(broken)


if __name__ == "__main__":
    unittest.main()
