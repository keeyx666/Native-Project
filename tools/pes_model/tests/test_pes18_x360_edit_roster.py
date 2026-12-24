import unittest
from tools.pes_model.pes18_x360_edit_roster import (
    APPEARANCE_ID_OFFSET, PLAYER_NAME_OFFSET, PLAYER_RECORD_SIZE,
    PLAYER_TABLE_OFFSET, SHIRT_NAME_OFFSET, TEAM_TABLE_OFFSET,
    RosterFormatError, parse_x360_edit_identity,
)


def fixture(players):
    data = bytearray(TEAM_TABLE_OFFSET)
    data[0x60:0x62] = len(players).to_bytes(2, "big")
    data[0x64:0x66] = (1).to_bytes(2, "big")
    for index, (raw_id, name, shirt, appearance_id) in enumerate(players):
        offset = PLAYER_TABLE_OFFSET + index * PLAYER_RECORD_SIZE
        data[offset:offset + 4] = raw_id
        data[offset + PLAYER_NAME_OFFSET:offset + PLAYER_NAME_OFFSET + len(name)] = name.encode()
        data[offset + SHIRT_NAME_OFFSET:offset + SHIRT_NAME_OFFSET + len(shirt)] = shirt.encode()
        data[offset + APPEARANCE_ID_OFFSET:offset + APPEARANCE_ID_OFFSET + 4] = appearance_id
    return bytes(data)


class Pes18X360IdentityParserTests(unittest.TestCase):
    def test_parses_counts_names_and_keeps_id_byte_order_unresolved(self):
        raw = fixture([
            (bytes.fromhex("0000005b"), "Lautaro Valenti", "L. VALENTI", bytes.fromhex("0000005b")),
            (bytes.fromhex("0000008d"), "Callum Doyle", "CALLUM DOYLE", bytes.fromhex("0000008d")),
        ])
        report = parse_x360_edit_identity(raw)
        self.assertEqual(report["header"]["player_count"], 2)
        self.assertEqual(report["header"]["team_count"], 1)
        self.assertEqual(report["players"][1]["name"], "Callum Doyle")
        self.assertEqual(report["players"][1]["player_id_be_candidate"], 141)
        self.assertIsNone(report["id_endianness"]["selected"])

    def test_checks_appearance_reference_as_raw_bytes(self):
        raw = fixture([
            (bytes.fromhex("0000005b"), "A Player", "PLAYER", bytes.fromhex("0000005b")),
            (bytes.fromhex("0000008d"), "B Player", "PLAYER", bytes.fromhex("00000000")),
        ])
        checks = parse_x360_edit_identity(raw)["identity_validation"]
        self.assertEqual(checks["appearance_reference_nonzero"], 1)
        self.assertEqual(checks["appearance_id_matches_player_id_raw_bytes"], 1)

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
        ])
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
