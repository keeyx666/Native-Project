import struct
import unittest

from tools.pes_model.pes18_edit_data import (
    DATA_HEADER_SIZE,
    EditDataError,
    PLAYER_RECORD_SIZE,
    parse_pes18_edit_data,
)


def build_edit_data(rows):
    data = bytearray(DATA_HEADER_SIZE + len(rows) * PLAYER_RECORD_SIZE)
    struct.pack_into("<H", data, 0x60, len(rows))
    struct.pack_into("<H", data, 0x64, 1)
    for index, row in enumerate(rows):
        offset = DATA_HEADER_SIZE + index * PLAYER_RECORD_SIZE
        struct.pack_into("<II", data, offset, row["player_id"], row["commentary_id"])
        name = row.get("name", "").encode("utf-8")
        print_name = row.get("print_name", "").encode("utf-8")
        data[offset + 0x34:offset + 0x34 + min(46, len(name))] = name[:46]
        data[offset + 0x62:offset + 0x62 + min(18, len(print_name))] = print_name[:18]
    return bytes(data)


class Pes18EditDataTests(unittest.TestCase):
    def test_reads_player_id_commentary_id_and_names(self):
        data = build_edit_data([
            {"player_id": 123456, "commentary_id": 654321, "name": "PLAYER ONE", "print_name": "ONE"},
            {"player_id": 234567, "commentary_id": 0xFFFFFFFF, "name": "PLAYER TWO", "print_name": "TWO"},
        ])
        report = parse_pes18_edit_data(data)
        self.assertEqual(report["player_count"], 2)
        self.assertEqual(report["team_count"], 1)
        self.assertEqual(report["unique_player_id_count"], 2)
        self.assertEqual(report["nonempty_commentary_reference_count"], 1)
        self.assertEqual(report["players"][0]["player_id"], 123456)
        self.assertEqual(report["players"][0]["commentary_name_id"], 654321)
        self.assertEqual(report["players"][0]["name"], "PLAYER ONE")
        self.assertIsNone(report["players"][1]["commentary_name_id"])

    def test_reports_duplicate_ids_without_silently_deduplicating(self):
        data = build_edit_data([
            {"player_id": 100, "commentary_id": 1000, "name": "A"},
            {"player_id": 100, "commentary_id": 1000, "name": "B"},
        ])
        report = parse_pes18_edit_data(data)
        self.assertEqual(report["duplicate_player_id_count"], 1)
        self.assertEqual(report["duplicate_commentary_reference_count"], 1)
        self.assertEqual(len(report["players"]), 2)

    def test_rejects_short_header(self):
        with self.assertRaisesRegex(EditDataError, "shorter than"):
            parse_pes18_edit_data(bytes(32))

    def test_rejects_implausible_player_count(self):
        data = bytearray(DATA_HEADER_SIZE)
        struct.pack_into("<H", data, 0x60, 0)
        with self.assertRaisesRegex(EditDataError, "player count"):
            parse_pes18_edit_data(bytes(data))

    def test_rejects_truncated_player_table(self):
        data = bytearray(DATA_HEADER_SIZE)
        struct.pack_into("<H", data, 0x60, 2)
        with self.assertRaisesRegex(EditDataError, "player table ends"):
            parse_pes18_edit_data(bytes(data))


if __name__ == "__main__":
    unittest.main()
