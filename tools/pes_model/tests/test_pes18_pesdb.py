import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_pesdb import (
    Pes18DatabaseError,
    parse_player_assignment_bin,
    parse_player_bin,
    parse_team_bin,
    validate_database,
)


def player(pid: int, name: str) -> bytes:
    row = bytearray(192)
    struct.pack_into(">I", row, 8, pid)
    row[144:144 + len(name)] = name.encode("utf-8")
    return bytes(row)


def team(tid: int, name: str) -> bytes:
    row = bytearray(1400)
    struct.pack_into(">I", row, 8, tid)
    row[24:24 + len(name)] = name.encode("utf-8")
    return bytes(row)


def assignment(entry_id: int, pid: int, tid: int, tail: bytes = b"\\x00\\x00\\x00\\x00") -> bytes:
    if len(tail) != 4:
        raise ValueError("PlayerAssignment tail must be exactly four bytes")
    return struct.pack(">III", entry_id, pid, tid) + tail


class Pes18DatabaseTests(unittest.TestCase):
    def test_player_stride_and_identity(self):
        result = parse_player_bin(player(101, "Test Player") + player(102, "Second Player"))
        self.assertEqual(result["record_count"], 2)
        self.assertEqual(result["unique_id_count"], 2)
        self.assertEqual(result["id_min"], 101)

    def test_reports_duplicate_player_ids(self):
        result = parse_player_bin(
            player(101, "First Name") + player(101, "Second Name")
        )
        self.assertEqual(result["unique_id_count"], 1)
        self.assertEqual(result["duplicate_record_count"], 1)
        self.assertEqual(result["duplicate_record_samples"][0]["records"][1]["name"], "Second Name")

    def test_team_stride_and_identity(self):
        result = parse_team_bin(team(200, "Test FC"))
        self.assertEqual(result["record_count"], 1)
        self.assertEqual(result["id_min"], 200)

    def test_reports_duplicate_team_ids(self):
        result = parse_team_bin(team(200, "First FC") + team(200, "Second FC"))
        self.assertEqual(result["unique_id_count"], 1)
        self.assertEqual(result["duplicate_record_count"], 1)

    def test_console_database_ids_are_big_endian(self):
        player_result = parse_player_bin(player(0x0001A100, "Console Player"))
        team_result = parse_team_bin(team(0x00000100, "Console FC"))
        self.assertEqual(player_result["id_min"], 0x0001A100)
        self.assertEqual(team_result["id_min"], 0x00000100)

    def test_assignment_tail_is_opaque(self):
        row = assignment(0x0000002A, 0x0001A100, 0x00000100, b"\\xA5\\x5A\\xC3\\x3C")
        result = parse_player_assignment_bin(
            row, {0x0001A100}, {0x00000100}
        )
        self.assertEqual(result["record_count"], 1)
        self.assertEqual(result["unique_player_count"], 1)
        self.assertEqual(result["unique_team_count"], 1)

    def test_assignment_cross_references(self):
        result = parse_player_assignment_bin(assignment(1, 101, 200), {101}, {200})
        self.assertEqual(result["record_count"], 1)
        self.assertEqual(result["unique_player_team_links"], 1)

    def test_rejects_missing_player_reference(self):
        with self.assertRaises(Pes18DatabaseError):
            parse_player_assignment_bin(struct.pack("<4I", 1, 999, 200, 0), {101}, {200})

    def test_rejects_missing_team_reference(self):
        with self.assertRaises(Pes18DatabaseError):
            parse_player_assignment_bin(struct.pack("<4I", 1, 101, 999, 0), {101}, {200})

    def test_reports_duplicate_player_team_link(self):
        row = struct.pack("<4I", 1, 101, 200, 0)
        result = parse_player_assignment_bin(
            row + assignment(2, 101, 200), {101}, {200}
        )
        self.assertEqual(result["duplicate_player_team_link_count"], 1)

    def test_rejects_misaligned_tables(self):
        with self.assertRaises(Pes18DatabaseError):
            parse_player_bin(b"x" * 193)
        with self.assertRaises(Pes18DatabaseError):
            parse_team_bin(b"x" * 1401)

    def test_end_to_end_three_tables(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            player_path = root / "Player.bin"
            assignment_path = root / "PlayerAssignment.bin"
            team_path = root / "Team.bin"
            player_path.write_bytes(player(101, "Test Player"))
            assignment_path.write_bytes(struct.pack("<4I", 1, 101, 200, 0))
            team_path.write_bytes(team(200, "Test FC"))
            result = validate_database(player_path, assignment_path, team_path)
            self.assertEqual(result["status"], "schema_validated")
            self.assertEqual(result["tables"]["Player.bin"]["record_count"], 1)


if __name__ == "__main__":
    unittest.main()
