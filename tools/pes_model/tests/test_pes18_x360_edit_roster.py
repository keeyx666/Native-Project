import unittest

from tools.pes_model.pes18_x360_edit_roster import (
    APPEARANCE_ID_OFFSET, PLAYER_NAME_OFFSET, PLAYER_RECORD_SIZE,
    PLAYER_TABLE_OFFSET, SHIRT_NAME_OFFSET, TEAM_NAME_OFFSET,
    TEAM_RECORD_SIZE, TEAM_ROSTER_OFFSET, TEAM_ROSTER_RECORD_SIZE,
    TEAM_ROSTER_SHIRT_NUMBERS_OFFSET, TEAM_TABLE_OFFSET, TEAM_EMBLEM_OFFSET,
    RosterFormatError, parse_x360_edit_identity,
)


def fixture(players, *, team_count=1, roster_rows=None, team_emblem_ids=None):
    data = bytearray(TEAM_ROSTER_OFFSET + team_count * TEAM_ROSTER_RECORD_SIZE)
    data[0x60:0x62] = len(players).to_bytes(2, "big")
    data[0x64:0x66] = team_count.to_bytes(2, "big")

    for index, (raw_id, name, shirt, appearance_id) in enumerate(players):
        offset = PLAYER_TABLE_OFFSET + index * PLAYER_RECORD_SIZE
        data[offset:offset + 4] = raw_id
        data[offset + PLAYER_NAME_OFFSET:offset + PLAYER_NAME_OFFSET + len(name)] = name.encode()
        data[offset + SHIRT_NAME_OFFSET:offset + SHIRT_NAME_OFFSET + len(shirt)] = shirt.encode()
        data[offset + APPEARANCE_ID_OFFSET:offset + APPEARANCE_ID_OFFSET + 4] = appearance_id

    for index in range(team_count):
        team_offset = TEAM_TABLE_OFFSET + index * TEAM_RECORD_SIZE
        team_id = index + 1
        data[team_offset:team_offset + 4] = team_id.to_bytes(4, "big")
        emblem_id = (team_emblem_ids or {}).get(index, 0x00FF)
        data[team_offset + TEAM_EMBLEM_OFFSET:team_offset + TEAM_EMBLEM_OFFSET + 2] = emblem_id.to_bytes(2, "big")
        name = f"Team {team_id}".encode()
        data[team_offset + TEAM_NAME_OFFSET:team_offset + TEAM_NAME_OFFSET + len(name)] = name

        roster_offset = TEAM_ROSTER_OFFSET + index * TEAM_ROSTER_RECORD_SIZE
        data[roster_offset:roster_offset + 4] = team_id.to_bytes(4, "big")
        row = (roster_rows or {}).get(index, [])
        for slot, player_index in enumerate(row):
            player_id = int.from_bytes(players[player_index][0], "big")
            start = roster_offset + 4 + slot * 4
            data[start:start + 4] = player_id.to_bytes(4, "big")
            data[roster_offset + TEAM_ROSTER_SHIRT_NUMBERS_OFFSET + slot] = 10 + slot

    return bytes(data)


class Pes18X360IdentityParserTests(unittest.TestCase):
    def test_parses_identity_team_and_assignment_tables(self):
        raw = fixture([
            (bytes.fromhex("0000005b"), "Lautaro Valenti", "L. VALENTI", bytes.fromhex("0000005b")),
            (bytes.fromhex("0000008d"), "Callum Doyle", "CALLUM DOYLE", bytes.fromhex("0000008d")),
        ], roster_rows={0: [0, 1]})
        report = parse_x360_edit_identity(raw)
        self.assertEqual(report["header"]["player_count"], 2)
        self.assertEqual(report["header"]["team_count"], 1)
        self.assertEqual(report["players"][1]["name"], "Callum Doyle")
        self.assertEqual(report["players"][1]["player_id_be_candidate"], 141)
        self.assertEqual(report["team_table"]["team_name_nonempty"], 1)
        self.assertEqual(report["team_roster_table"]["team_id_raw_match_count"], 1)
        self.assertEqual(report["team_roster_table"]["nonzero_player_slot_count"], 2)
        self.assertEqual(report["team_roster_table"]["player_references_matched_to_be_candidate"], 2)
        self.assertEqual([row["player_id_be_candidate"] for row in report["team_assignments"]], [91, 141])
        self.assertIsNone(report["id_endianness"]["selected"])

    def test_indexes_team_emblem_id_as_big_and_little_endian_candidates(self):
        raw = fixture([
            (bytes.fromhex("0000005b"), "A Player", "PLAYER", bytes.fromhex("0000005b")),
        ], team_emblem_ids={0: 0x0017})
        report = parse_x360_edit_identity(raw)
        team = report["teams"][0]
        self.assertEqual(team["raw_team_emblem_id_hex"], "0017")
        self.assertEqual(team["team_emblem_id_be_candidate"], 23)
        self.assertEqual(team["team_emblem_id_le_candidate"], 5888)
        self.assertEqual(report["team_table"]["team_emblem_offset"], TEAM_EMBLEM_OFFSET)
        self.assertIsNone(report["team_table"]["team_emblem_endianness_selected"])

    def test_team_emblem_default_marker_is_preserved_without_mapping(self):
        raw = fixture([
            (bytes.fromhex("0000005b"), "A Player", "PLAYER", bytes.fromhex("0000005b")),
        ], team_emblem_ids={0: 0x00FF})
        team = parse_x360_edit_identity(raw)["teams"][0]
        self.assertEqual(team["team_emblem_id_be_candidate"], 0x00FF)
        self.assertEqual(team["team_emblem_id_le_candidate"], 0xFF00)

    def test_checks_appearance_reference_as_raw_bytes(self):
        raw = fixture([
            (bytes.fromhex("0000005b"), "A Player", "PLAYER", bytes.fromhex("0000005b")),
            (bytes.fromhex("0000008d"), "B Player", "PLAYER", bytes.fromhex("00000000")),
        ], roster_rows={0: [0, 1]})
        checks = parse_x360_edit_identity(raw)["identity_validation"]
        self.assertEqual(checks["appearance_reference_nonzero"], 1)
        self.assertEqual(checks["appearance_id_matches_player_id_raw_bytes"], 1)

    def test_rejects_team_roster_team_id_mismatch(self):
        raw = bytearray(fixture([
            (bytes.fromhex("0000005b"), "A Player", "PLAYER", bytes.fromhex("0000005b")),
        ]))
        raw[TEAM_ROSTER_OFFSET:TEAM_ROSTER_OFFSET + 4] = (999).to_bytes(4, "big")
        with self.assertRaisesRegex(RosterFormatError, "Team ID does not match"):
            parse_x360_edit_identity(bytes(raw))

    def test_rejects_team_roster_reference_to_unknown_player(self):
        raw = bytearray(fixture([
            (bytes.fromhex("0000005b"), "A Player", "PLAYER", bytes.fromhex("0000005b")),
        ]))
        raw[TEAM_ROSTER_OFFSET + 4:TEAM_ROSTER_OFFSET + 8] = (999).to_bytes(4, "big")
        with self.assertRaisesRegex(RosterFormatError, "do not exist"):
            parse_x360_edit_identity(bytes(raw))

    def test_rejects_count_above_reserved_capacity(self):
        raw = bytearray(TEAM_TABLE_OFFSET)
        raw[0x60:0x62] = (21001).to_bytes(2, "big")
        raw[0x64:0x66] = (1).to_bytes(2, "big")
        with self.assertRaises(RosterFormatError):
            parse_x360_edit_identity(bytes(raw))

    def test_rejects_payload_shorter_than_team_table_boundary(self):
        raw = bytearray(TEAM_TABLE_OFFSET - 1)
        raw[0x60:0x62] = (1).to_bytes(2, "big")
        raw[0x64:0x66] = (1).to_bytes(2, "big")
        with self.assertRaises(RosterFormatError):
            parse_x360_edit_identity(bytes(raw))

    def test_rejects_duplicate_player_ids(self):
        raw = fixture([
            (bytes.fromhex("0000005b"), "A Player", "PLAYER", bytes.fromhex("0000005b")),
            (bytes.fromhex("0000005b"), "B Player", "PLAYER", bytes.fromhex("0000005b")),
        ], roster_rows={0: [0, 1]})
        with self.assertRaises(RosterFormatError):
            parse_x360_edit_identity(raw)

    def test_rejects_invalid_utf8(self):
        raw = bytearray(fixture([
            (bytes.fromhex("0000005b"), "A Player", "PLAYER", bytes.fromhex("0000005b")),
        ]))
        offset = PLAYER_TABLE_OFFSET + PLAYER_NAME_OFFSET
        raw[offset:offset + 2] = b"\xff\xfe"
        with self.assertRaises(RosterFormatError):
            parse_x360_edit_identity(bytes(raw))


if __name__ == "__main__":
    unittest.main()
