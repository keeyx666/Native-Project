import unittest

from tools.pes_model.pes18_x360_edit_metadata import (
    COMPETITION_ENTRY_OFFSET,
    COMPETITION_OFFSET,
    MANAGER_OFFSET,
    STADIUM_OFFSET,
    TEAM_TABLE_OFFSET,
    EditMetadataFormatError,
    parse_x360_edit_metadata,
)


def fixture():
    data = bytearray(COMPETITION_ENTRY_OFFSET + 752 * 4)
    data[0x60:0x62] = (2).to_bytes(2, "big")
    data[0x64:0x66] = (599).to_bytes(2, "big")
    # Independent player-table nationality IDs used for Manager endian cross-check.
    data[0x7C + 0x0A:0x7C + 0x0C] = (144).to_bytes(2, "big")
    data[0x7C + 0xBC + 0x0A:0x7C + 0xBC + 0x0C] = (200).to_bytes(2, "big")
    for i in range(599):
        off = TEAM_TABLE_OFFSET + i * 0x1E0
        data[off:off + 4] = (i + 1).to_bytes(4, "big")
    unused_team = TEAM_TABLE_OFFSET + 599 * 0x1E0
    data[unused_team:unused_team + 4] = (0x3FFFF).to_bytes(4, "big")

    for i in range(763):
        off = MANAGER_OFFSET + i * 0x58
        data[off:off + 4] = (10001 + i).to_bytes(4, "big")
        data[off + 4:off + 6] = (144).to_bytes(2, "big")
        data[off + 6:off + 8] = (65535).to_bytes(2, "big")
        name = f"Manager {i}".encode()
        data[off + 9:off + 9 + len(name)] = name
    for i in range(763, 850):
        off = MANAGER_OFFSET + i * 0x58
        data[off:off + 4] = b"\xff" * 4

    for i in range(45):
        off = COMPETITION_OFFSET + i * 0x7C
        data[off:off + 4] = ((i + 1) * 0x10000 + 0xFFFF).to_bytes(4, "big")
        name = f"Competition {i}".encode()
        data[off + 0x0E:off + 0x0E + len(name)] = name
    for i in range(45, 50):
        off = COMPETITION_OFFSET + i * 0x7C
        data[off:off + 4] = (0xFFFF0000).to_bytes(4, "big")

    for i in range(44):
        off = STADIUM_OFFSET + i * 0x80
        data[off:off + 4] = ((i + 1) << 16).to_bytes(4, "big")
        name = f"Stadium {i}".encode()
        data[off + 4:off + 4 + len(name)] = name
    stadium_unused = STADIUM_OFFSET + 44 * 0x80
    data[stadium_unused:stadium_unused + 4] = (0xFFFF0000).to_bytes(4, "big")

    for i in range(478):
        off = COMPETITION_ENTRY_OFFSET + i * 4
        data[off:off + 4] = (i + 1).to_bytes(4, "big")
    for i in range(478, 506):
        off = COMPETITION_ENTRY_OFFSET + i * 4
        data[off:off + 4] = b"\0" * 4
    for i in range(506, 752):
        off = COMPETITION_ENTRY_OFFSET + i * 4
        data[off:off + 4] = (0x3FFFF).to_bytes(4, "big")
    return bytes(data)


class Pes18X360EditMetadataTests(unittest.TestCase):
    def test_indexes_managers_competitions_stadiums_and_team_sequence(self):
        report = parse_x360_edit_metadata(fixture())
        self.assertEqual(report["status"], "x360_edit_metadata_tables_indexed")
        self.assertEqual(report["summary"]["manager_count"], 763)
        self.assertEqual(report["summary"]["competition_count"], 45)
        self.assertEqual(report["summary"]["stadium_count"], 44)
        self.assertEqual(report["summary"]["opaque_records"], 2500)
        self.assertEqual(report["summary"]["competition_entry_verified_team_references"], 478)
        self.assertEqual(report["summary"]["competition_entry_empty"], 28)
        self.assertEqual(report["summary"]["competition_entry_markers"], 246)
        self.assertEqual(report["summary"]["manager_nationality_rows_matching_player_catalog_be"], 763)
        self.assertEqual(report["summary"]["manager_nationality_rows_matching_player_catalog_le"], 0)
        self.assertTrue(report["validation"]["all_manager_nationality_be_values_match_player_catalog"])
        self.assertEqual(report["managers"][0]["nationality_id_be_candidate"], 144)
        self.assertEqual(report["managers"][0]["nationality_id_le_candidate"], 36864)
        self.assertEqual(report["managers"][0]["manager_name"], "Manager 0")
        self.assertEqual(report["competitions"][0]["display_name_candidate"], "Competition 0")
        self.assertEqual(report["stadiums"][0]["stadium_name"], "Stadium 0")

    def test_rejects_invalid_manager_utf8(self):
        data = bytearray(fixture())
        data[MANAGER_OFFSET + 9:MANAGER_OFFSET + 11] = b"\xff\xfe"
        with self.assertRaisesRegex(EditMetadataFormatError, "invalid UTF-8 in Manager name"):
            parse_x360_edit_metadata(bytes(data))

    def test_rejects_unmatched_team_reference(self):
        data = bytearray(fixture())
        data[COMPETITION_ENTRY_OFFSET:COMPETITION_ENTRY_OFFSET + 4] = (999999).to_bytes(4, "big")
        with self.assertRaisesRegex(EditMetadataFormatError, "unmatched nonempty Team ID"):
            parse_x360_edit_metadata(bytes(data))

    def test_rejects_nonempty_unused_competition_row(self):
        data = bytearray(fixture())
        off = COMPETITION_OFFSET + 49 * 0x7C
        data[off + 4] = 1
        with self.assertRaisesRegex(EditMetadataFormatError, "unused Competition row"):
            parse_x360_edit_metadata(bytes(data))

    def test_rejects_truncated_competition_entry_section(self):
        data = fixture()[:-1]
        with self.assertRaisesRegex(EditMetadataFormatError, "Competition Entry table exceeds"):
            parse_x360_edit_metadata(data)


if __name__ == "__main__":
    unittest.main()
