import struct
import unittest

from tools.pes_model.cpk_sparse_utf_inventory import CpkError, MAX_PACKET, read_utf_packet
from tools.pes_model.cpk_utf_inventory import parse_utf, probe_utf_layout


def minimal_utf_table(table_name=b"CpkTocInfo"):
    column_name = b"Name"
    strings = table_name + b"\x00" + column_name + b"\x00"
    total_size = 54
    packet = bytearray(total_size)
    packet[:4] = b"@UTF"
    struct.pack_into(">IIII", packet, 4, 46, 29, 30, 46)
    struct.pack_into(">IHHI", packet, 20, 0, 1, 1, 1)
    packet[32] = 0x10
    struct.pack_into(">I", packet, 33, len(table_name) + 1)
    packet[37] = 0
    packet[38:38 + len(strings)] = strings
    return bytes(packet)


def utf_table_with_raw_descriptor(descriptor: bytes, row_bytes: bytes, table_name=b"CpkTocInfo", column_name=b"Name"):
    strings = table_name + b"\\x00" + column_name + b"\\x00"
    rows_offset = 32 + len(descriptor)
    strings_offset = rows_offset + len(row_bytes)
    data_offset = strings_offset + len(strings)
    packet = bytearray(data_offset)
    packet[:4] = b"@UTF"
    struct.pack_into(
        ">IIII",
        packet,
        4,
        len(packet) - 8,
        rows_offset - 8,
        strings_offset - 8,
        data_offset - 8,
    )
    struct.pack_into(">IHHI", packet, 20, 0, 1, len(row_bytes), 1)
    packet[32:rows_offset] = descriptor
    packet[rows_offset:strings_offset] = row_bytes
    packet[strings_offset:data_offset] = strings
    return bytes(packet)


class DatabasePathCandidateTests(unittest.TestCase):
    def test_recognizes_known_pes_database_files(self):
        from tools.pes_model.cpk_sparse_utf_inventory import is_player_database_path
        self.assertTrue(is_player_database_path("common/etc/pesdb/Player.bin"))
        self.assertTrue(is_player_database_path("common/character0/model/character/appearance/PlayerAppearance.bin"))
        self.assertTrue(is_player_database_path("common/etc/pesdb/PlayerAssignment.bin"))

    def test_recognizes_full_known_player_and_team_database_set(self):
        from tools.pes_model.cpk_sparse_utf_inventory import is_player_database_path
        paths = [
            "common/etc/pesdb/Player.bin",
            "common/etc/pesdb/Coach.bin",
            "common/etc/pesdb/PlayerAssignment.bin",
            "common/etc/pesdb/Team.bin",
            "common/etc/pesdb/Competition.bin",
            "common/etc/pesdb/CompetitionEntry.bin",
            "common/etc/pesdb/CompetitionRegulation.bin",
            "common/etc/pesdb/Stadium.bin",
            "common/etc/pesdb/Tactics.bin",
            "common/etc/pesdb/TacticsFormation.bin",
            "common/character0/model/character/appearance/PlayerAppearance.bin",
            "common/character0/model/character/appearance/RefereeAppearance.bin",
        ]
        for path in paths:
            with self.subTest(path=path):
                self.assertTrue(is_player_database_path(path))

    def test_ignores_unrelated_audio_and_model_files(self):
        from tools.pes_model.cpk_sparse_utf_inventory import is_player_database_path
        self.assertFalse(is_player_database_path("sound/callname/player.acb"))
        self.assertFalse(is_player_database_path("model/player/body.fmdl"))


class UtfDescriptorDiagnosticTests(unittest.TestCase):
    def test_probe_preserves_normal_five_byte_descriptor(self):
        name_offset = len(b"CpkTocInfo") + 1
        descriptor = b"\\x50" + struct.pack(">I", name_offset)
        packet = utf_table_with_raw_descriptor(descriptor, b"\\x42")
        parsed = parse_utf(packet, 0)
        probe = probe_utf_layout(packet, 0)

        self.assertIsNotNone(parsed)
        self.assertEqual(parsed["columns"][0]["name"], "Name")
        self.assertEqual(parsed["column_descriptors"][0]["fixed5_raw_hex"], descriptor.hex())
        self.assertEqual(probe["descriptor_region_length"], 5)
        self.assertEqual(probe["descriptor_region_hex"], descriptor.hex())

    def test_probe_captures_candidate_three_byte_padding_without_reinterpreting(self):
        name_offset = len(b"CpkTocInfo") + 1
        descriptor = b"\\x00\\x00\\x00\\x00\\x50" + struct.pack(">I", name_offset)
        packet = utf_table_with_raw_descriptor(descriptor, b"\\x42")
        parsed = parse_utf(packet, 0)
        probe = probe_utf_layout(packet, 0)

        self.assertIsNotNone(parsed)
        self.assertEqual(parsed["columns"][0]["name"], "")
        self.assertEqual(probe["descriptor_region_length"], 8)
        self.assertEqual(probe["descriptor_region_hex"], descriptor.hex())
        self.assertEqual(probe["column_count"], 1)
        self.assertEqual(probe["table_name_probe"], "CpkTocInfo")

    def test_invalid_utf_packet_carries_bounded_raw_descriptor_evidence(self):
        name_offset = len(b"CpkTocInfo") + 1
        descriptor = b"\\xF0" + struct.pack(">I", name_offset)
        packet = utf_table_with_raw_descriptor(descriptor, b"\\x42")
        blob = b"TOC " + bytes(4) + struct.pack("<Q", len(packet)) + packet
        reader = lambda offset, length: blob[offset:offset + length]

        with self.assertRaises(CpkError) as caught:
            read_utf_packet(reader, 0, b"TOC ", len(blob))

        diagnostic = caught.exception.diagnostic
        self.assertEqual(diagnostic["descriptor_region_hex"], descriptor.hex())
        self.assertEqual(len(diagnostic["decrypted_payload_prefix_hex"]) // 2, len(packet))
        self.assertLessEqual(len(diagnostic["decrypted_payload_prefix_hex"]), 1024)


class SparseCpkPacketTests(unittest.TestCase):
    @staticmethod
    def packet_header(tag: bytes, payload_length: int) -> bytes:
        return tag + bytes(4) + struct.pack("<Q", payload_length)

    def test_rejects_wrong_packet_tag_without_fallback_size(self):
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

    def test_fallback_parses_declared_size_utf_when_packet_tag_unverified(self):
        utf = minimal_utf_table()
        blob = b"XX??" + bytes(12) + utf
        reader = lambda offset, length: blob[offset:offset + length]
        parsed, size = read_utf_packet(
            reader, 0, b"TOC ", len(blob), declared_payload_size=len(utf)
        )
        self.assertEqual(parsed["table_name"], "CpkTocInfo")
        self.assertFalse(parsed["_packet_tag_verified"])
        self.assertEqual(size, len(utf))


if __name__ == "__main__":
    unittest.main()
