import struct
import unittest

from tools.pes_model.cpk_sparse_utf_inventory import (
    CpkError, MAX_PACKET, read_utf_packet,
    cpk_directory_table_diagnostic, has_usable_cpk_directory,
)
from tools.pes_model.cpk_utf_inventory import SIZES, parse_utf, probe_utf_layout, value_at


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
    strings = table_name + b"\x00" + column_name + b"\x00"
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


def utf_table_with_raw_schema(schema: bytes, row_bytes: bytes, strings: bytes, column_count: int, table_name_offset: int = 7):
    rows_offset = 32 + len(schema)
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
    struct.pack_into(
        ">IHHI",
        packet,
        20,
        table_name_offset,
        column_count,
        len(row_bytes),
        1,
    )
    packet[32:rows_offset] = schema
    packet[rows_offset:strings_offset] = row_bytes
    packet[strings_offset:data_offset] = strings
    return bytes(packet)



class UtfNumericValueTests(unittest.TestCase):
    def test_decodes_all_numeric_types_with_correct_signedness_and_width(self):
        cases = [
            (0, struct.pack(">B", 250), 250),
            (1, struct.pack(">b", -12), -12),
            (2, struct.pack(">H", 65000), 65000),
            (3, struct.pack(">h", -1234), -1234),
            (4, struct.pack(">I", 4000000000), 4000000000),
            (5, struct.pack(">i", -1234567), -1234567),
            (6, struct.pack(">Q", 2**63 + 9), 2**63 + 9),
            (7, struct.pack(">q", -(2**40)), -(2**40)),
            (8, struct.pack(">f", 1.25), 1.25),
            (9, struct.pack(">d", 3.141592653589793), 3.141592653589793),
        ]
        self.assertEqual(set(SIZES), set(range(12)))
        for value_type, payload, expected in cases:
            with self.subTest(value_type=value_type):
                actual = value_at(payload, 0, value_type, 0, 0, len(payload))
                self.assertAlmostEqual(actual, expected)

    def test_decodes_string_and_data_references_with_bounds(self):
        string_payload = struct.pack(">I", 1) + b"\x00Player\x00"
        self.assertEqual(
            value_at(string_payload, 0, 10, 4, 0, len(string_payload)),
            "Player",
        )
        data_payload = bytearray(20)
        struct.pack_into(">II", data_payload, 0, 2, 3)
        self.assertEqual(
            value_at(data_payload, 0, 11, 0, 10, len(data_payload)),
            {"data_offset": 12, "data_size": 3},
        )

    def test_rejects_truncated_numeric_and_out_of_range_references(self):
        with self.assertRaisesRegex(ValueError, "truncated UTF value"):
            value_at(b"\x01", 0, 5, 0, 0, 1)
        with self.assertRaisesRegex(ValueError, "outside the string area"):
            value_at(struct.pack(">I", 50), 0, 10, 0, 0, 8)
        with self.assertRaisesRegex(ValueError, "outside the data area"):
            value_at(struct.pack(">II", 5, 4), 0, 11, 0, 10, 15)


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
        descriptor = b"\x50" + struct.pack(">I", name_offset)
        packet = utf_table_with_raw_descriptor(descriptor, b"\x42")
        parsed = parse_utf(packet, 0)
        probe = probe_utf_layout(packet, 0)

        self.assertIsNotNone(parsed)
        self.assertEqual(parsed["columns"][0]["name"], "Name")
        self.assertEqual(parsed["column_descriptors"][0]["fixed5_raw_hex"], descriptor.hex())
        self.assertEqual(probe["descriptor_region_length"], 5)
        self.assertEqual(probe["descriptor_region_hex"], descriptor.hex())

    def test_probe_captures_candidate_three_byte_padding_without_reinterpreting(self):
        name_offset = len(b"CpkTocInfo") + 1
        descriptor = b"\x00\x00\x00\x00\x50" + struct.pack(">I", name_offset)
        packet = utf_table_with_raw_descriptor(descriptor, b"\x42")
        parsed = parse_utf(packet, 0)
        probe = probe_utf_layout(packet, 0)

        self.assertIsNotNone(parsed)
        self.assertEqual(parsed["columns"][0]["name"], "")
        self.assertEqual(probe["descriptor_region_length"], 9)
        self.assertEqual(probe["descriptor_region_hex"], descriptor.hex())
        self.assertEqual(probe["column_count"], 1)
        self.assertEqual(probe["table_name_probe"], "CpkTocInfo")

    def test_cpktocinfoex_44_byte_schema_includes_constant_value_not_padding(self):
        strings = (
            b"<NULL>\x00CpkTocInfoEx\x00DirName\x00FileName\x00FileSize\x00"
            b"ExtractSize\x00FileOffset\x00ID\x00UserString\x00CRC\x00"
        )
        schema = b"".join([
            b"\x5a" + struct.pack(">I", 20),  # DirName: row string
            b"\x5a" + struct.pack(">I", 28),  # FileName: row string
            b"\x54" + struct.pack(">I", 37),  # FileSize: row u32
            b"\x54" + struct.pack(">I", 46),  # ExtractSize: row u32
            b"\x56" + struct.pack(">I", 58),  # FileOffset: row u64
            b"\x54" + struct.pack(">I", 69),  # ID: row u32
            b"\x3a" + struct.pack(">I", 72) + struct.pack(">I", 0),  # UserString: constant string
            b"\x54" + struct.pack(">I", 83),  # CRC: row u32
        ])
        packet = utf_table_with_raw_schema(schema, bytes(32), strings, 8)
        parsed = parse_utf(packet, 0)
        probe = probe_utf_layout(packet, 0)

        self.assertIsNotNone(parsed)
        self.assertEqual(
            [column["name"] for column in parsed["columns"]],
            ["DirName", "FileName", "FileSize", "ExtractSize", "FileOffset", "ID", "UserString", "CRC"],
        )
        self.assertEqual(probe["descriptor_region_length"], 44)
        self.assertEqual(probe["descriptor_region_hex"], schema.hex())
        self.assertEqual(parsed["columns"][6]["flags"] & 0xF0, 0x30)

    def test_unresolved_leading_names_do_not_shift_later_five_byte_descriptors(self):
        strings = (
            b"<NULL>\x00CpkTocInfoEx\x00DirName\x00FileName\x00FileSize\x00"
            b"ExtractSize\x00FileOffset\x00ID\x00UserString\x00CRC\x00"
        )
        schema = b"".join([
            bytes.fromhex("5a70000014"),  # unresolved name offset
            bytes.fromhex("5a7d00001c"),  # unresolved name offset
            bytes.fromhex("54814cc660"),  # unresolved name offset
            b"\x54" + struct.pack(">I", 46),
            b"\x56" + struct.pack(">I", 58),
            b"\x54" + struct.pack(">I", 69),
            b"\x3a" + struct.pack(">I", 72) + struct.pack(">I", 0),
            b"\x54" + struct.pack(">I", 83),
        ])
        packet = utf_table_with_raw_schema(schema, bytes(32), strings, 8)
        parsed = parse_utf(packet, 0)
        probe = probe_utf_layout(packet, 0)

        self.assertIsNotNone(parsed)
        self.assertEqual(
            [column["name"] for column in parsed["columns"]],
            ["", "", "", "ExtractSize", "FileOffset", "ID", "UserString", "CRC"],
        )
        self.assertEqual(
            [column["name"] for column in parsed["columns"]][3:],
            ["ExtractSize", "FileOffset", "ID", "UserString", "CRC"],
        )
        self.assertEqual(probe["descriptor_region_length"], 44)
        self.assertEqual(probe["descriptor_region_hex"], schema.hex())
        self.assertEqual(parsed["columns"][6]["flags"] & 0xF0, 0x30)

    def test_constant_user_string_value_is_not_misread_as_a_zero_flag(self):
        strings = (
            b"<NULL>\x00CpkTocInfoEx\x00DirName\x00FileName\x00FileSize\x00"
            b"ExtractSize\x00FileOffset\x00ID\x00UserString\x00CRC\x00"
        )
        schema = b"".join([
            b"\x5a" + struct.pack(">I", 20),
            b"\x5a" + struct.pack(">I", 28),
            b"\x54" + struct.pack(">I", 37),
            b"\x54" + struct.pack(">I", 46),
            b"\x56" + struct.pack(">I", 58),
            b"\x54" + struct.pack(">I", 69),
            b"\x3a" + struct.pack(">I", 72) + struct.pack(">I", 0),
            b"\x54" + struct.pack(">I", 83),
        ])
        packet = utf_table_with_raw_schema(schema, bytes(32), strings, 8)
        parsed = parse_utf(packet, 0)
        probe = probe_utf_layout(packet, 0)

        self.assertIsNotNone(parsed)
        # The four zero bytes after UserString's descriptor are its 4-byte
        # constant value. The CRC descriptor begins immediately after them.
        self.assertEqual(parsed["column_descriptors"][6]["flag_fixed5"], 0x3A)
        self.assertEqual(parsed["column_descriptors"][7]["descriptor_offset"], 71)
        self.assertEqual(parsed["column_descriptors"][7]["flag_fixed5"], 0x54)
        self.assertEqual(parsed["columns"][7]["name"], "CRC")
        self.assertNotIn("zero_flag_skip3_candidates", probe)

    def test_invalid_utf_packet_carries_bounded_raw_descriptor_evidence(self):
        name_offset = len(b"CpkTocInfo") + 1
        descriptor = b"\xF0" + struct.pack(">I", name_offset)
        packet = utf_table_with_raw_descriptor(descriptor, b"\x42")
        blob = b"TOC " + bytes(4) + struct.pack("<Q", len(packet)) + packet
        reader = lambda offset, length: blob[offset:offset + length]

        with self.assertRaises(CpkError) as caught:
            read_utf_packet(reader, 0, b"TOC ", len(blob))

        diagnostic = caught.exception.diagnostic
        self.assertEqual(diagnostic["descriptor_region_hex"], descriptor.hex())
        self.assertEqual(len(diagnostic["decrypted_payload_prefix_hex"]) // 2, len(packet))
        self.assertLessEqual(len(diagnostic["decrypted_payload_prefix_hex"]), 1024)



class CpkTocSchemaRecoveryTests(unittest.TestCase):
    @staticmethod
    def _toc_packet(schema: bytes, *, table_name: bytes = b"CpkTocInfoEx", reverse_name_order: bool = False):
        column_names = (
            b"FileName\x00DirName\x00" if reverse_name_order
            else b"DirName\x00FileName\x00"
        )
        strings = (
            b"<NULL>\x00" + table_name + b"\x00"
            + column_names + b"FileSize\x00ExtractSize\x00"
            + b"FileOffset\x00ID\x00UserString\x00CRC\x00"
            + b"common/etc/pesdb\x00Player.bin\x00"
        )
        dir_offset = strings.index(b"common/etc/pesdb\x00")
        file_offset = strings.index(b"Player.bin\x00")
        row = struct.pack(">IIIIQII", dir_offset, file_offset, 123, 123, 4096, 7, 0)
        utf = utf_table_with_raw_schema(schema, row, strings, 8, table_name_offset=7)
        return b"TOC " + bytes(4) + struct.pack("<Q", len(utf)) + utf

    def test_recovers_obfuscated_cpktocinfoex_descriptors_and_keeps_real_row_values(self):
        # Exact descriptor pattern observed in partial Release CPK TOCs (including
        # the damaged UserString flag). Only schema bytes are reconstructed.
        schema = bytes.fromhex(
            "5af405d0045a302c750c542feb9f245468ffe72e"
            "560ecd372a54ec18d0452a70000048000000005400000053"
        )
        blob = self._toc_packet(schema)
        reader = lambda offset, length: blob[offset:offset + length]
        parsed, packet_size = read_utf_packet(
            reader, 0, b"TOC ", len(blob), expected_row_count=1
        )

        self.assertEqual(parsed["table_name"], "CpkTocInfoEx")
        self.assertEqual(
            [column["name"] for column in parsed["columns"]],
            ["DirName", "FileName", "FileSize", "ExtractSize", "FileOffset", "ID", "UserString", "CRC"],
        )
        self.assertEqual(parsed["rows"][0]["DirName"], "common/etc/pesdb")
        self.assertEqual(parsed["rows"][0]["FileName"], "Player.bin")
        self.assertEqual(parsed["rows"][0]["FileSize"], 123)
        self.assertEqual(parsed["rows"][0]["ExtractSize"], 123)
        self.assertEqual(parsed["rows"][0]["FileOffset"], 4096)
        self.assertEqual(parsed["rows"][0]["ID"], 7)
        self.assertEqual(parsed["rows"][0]["CRC"], 0)
        self.assertEqual(packet_size, len(blob) - 16)
        self.assertEqual(
            parsed["_schema_recovery"]["method"],
            "canonical_cpktocinfoex_descriptor_rebuild_v1",
        )
        self.assertEqual(
            parsed["_schema_recovery"]["preserved_user_string_constant_hex"],
            "00000000",
        )

    def test_recovers_leading_descriptor_offsets_even_when_original_utf_parse_succeeds(self):
        # Mirrors CPK 01/24: the original UTF parser can read the table but loses
        # the first three column names, causing the directory inventory to miss it.
        schema = bytes.fromhex(
            "5a700000145a7d00001c54814cc660540000002e"
            "560000003a54000000453a00000048000000005400000053"
        )
        blob = self._toc_packet(schema)
        reader = lambda offset, length: blob[offset:offset + length]
        parsed, _ = read_utf_packet(reader, 0, b"TOC ", len(blob), expected_row_count=1)

        self.assertEqual(parsed["rows"][0]["FileName"], "Player.bin")
        self.assertEqual(parsed["rows"][0]["DirName"], "common/etc/pesdb")
        self.assertIn("_schema_recovery", parsed)

    def test_recovers_toc_when_string_table_stores_filename_before_dirname(self):
        schema = bytes.fromhex(
            "5af405d0045a302c750c542feb9f245468ffe72e"
            "560ecd372a54ec18d0452a70000048000000005400000053"
        )
        blob = self._toc_packet(schema, reverse_name_order=True)
        reader = lambda offset, length: blob[offset:offset + length]
        parsed, _ = read_utf_packet(reader, 0, b"TOC ", len(blob), expected_row_count=1)

        self.assertEqual(parsed["rows"][0]["DirName"], "common/etc/pesdb")
        self.assertEqual(parsed["rows"][0]["FileName"], "Player.bin")
        self.assertIn("_schema_recovery", parsed)

    def test_refuses_a_different_toc_table_layout(self):
        schema = bytes.fromhex(
            "5af405d0045a302c750c542feb9f245468ffe72e"
            "560ecd372a54ec18d0452a70000048000000005400000053"
        )
        blob = self._toc_packet(schema, table_name=b"OtherTocTable")
        reader = lambda offset, length: blob[offset:offset + length]
        with self.assertRaisesRegex(CpkError, "invalid CRI UTF table"):
            read_utf_packet(reader, 0, b"TOC ", len(blob), expected_row_count=1)


class DirectorySchemaValidationTests(unittest.TestCase):
    def test_accepts_toc_with_required_file_directory_columns_and_rows(self):
        table = {
            "table_name": "CpkTocInfoEx",
            "columns": [
                {"name": name}
                for name in ("DirName", "FileName", "FileSize", "ExtractSize", "FileOffset", "ID")
            ],
            "rows": [{
                "DirName": "common/etc/pesdb",
                "FileName": "Player.bin",
                "FileSize": 1024,
                "ExtractSize": 1024,
                "FileOffset": 4096,
                "ID": 1,
            }],
        }
        diagnostic = cpk_directory_table_diagnostic(table)
        self.assertTrue(diagnostic["usable_directory_table"])
        self.assertEqual(diagnostic["missing_required_columns"], [])
        self.assertEqual(diagnostic["nonempty_filename_rows"], 1)
        report = {
            "directory_entry_count": 1,
            "directory_table_validation": {"usable_table_count": 1},
        }
        self.assertTrue(has_usable_cpk_directory(report))

    def test_rejects_toc_name_without_file_name_and_file_size_schema(self):
        # Mirrors the observed CpkTocInfoEx columns in CPK 01, 13 and 24:
        # the table name exists, but the first three column names are unresolved.
        table = {
            "table_name": "CpkTocInfoEx",
            "columns": [
                {"name": name}
                for name in ("", "", "", "ExtractSize", "FileOffset", "ID", "UserString", "CRC")
            ],
            "rows": [{"": "opaque", "ExtractSize": 100, "FileOffset": 200}],
        }
        diagnostic = cpk_directory_table_diagnostic(table)
        self.assertFalse(diagnostic["usable_directory_table"])
        self.assertEqual(
            diagnostic["missing_required_columns"],
            ["FileName", "FileSize"],
        )
        report = {
            "directory_entry_count": 0,
            "directory_table_validation": {"usable_table_count": 0},
        }
        self.assertFalse(has_usable_cpk_directory(report))

    def test_rejects_toc_schema_without_any_nonempty_file_name_rows(self):
        table = {
            "table_name": "CpkTocInfo",
            "columns": [
                {"name": name}
                for name in ("FileName", "FileOffset", "FileSize", "ExtractSize")
            ],
            "rows": [{"FileName": "", "FileOffset": 0, "FileSize": 0, "ExtractSize": 0}],
        }
        self.assertFalse(cpk_directory_table_diagnostic(table)["usable_directory_table"])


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
