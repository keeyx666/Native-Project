import struct
import unittest

from tools.pes_model.cpk_sparse_utf_inventory import CpkError, MAX_PACKET, read_utf_packet


class SparseCpkPacketTests(unittest.TestCase):
    @staticmethod
    def packet_header(tag: bytes, payload_length: int) -> bytes:
        return tag + bytes(4) + struct.pack("<Q", payload_length)

    def test_rejects_wrong_packet_tag(self):
        blob = self.packet_header(b"NOPE", 1) + b"x"
        reader = lambda offset, length: blob[offset:offset + length]
        with self.assertRaisesRegex(CpkError, "expected packet"):
            read_utf_packet(reader, 0, b"CPK ", len(blob))

    def test_rejects_packet_past_end_of_file(self):
        blob = self.packet_header(b"CPK ", 32)
        reader = lambda offset, length: blob[offset:offset + length]
        with self.assertRaisesRegex(CpkError, "exceeds CPK size"):
            read_utf_packet(reader, 0, b"CPK ", len(blob))

    def test_rejects_unbounded_utf_packet_size(self):
        blob = self.packet_header(b"CPK ", MAX_PACKET + 1)
        reader = lambda offset, length: blob[offset:offset + length]
        with self.assertRaisesRegex(CpkError, "outside"):
            read_utf_packet(reader, 0, b"CPK ", len(blob))


if __name__ == "__main__":
    unittest.main()
