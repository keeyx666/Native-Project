import struct
import tempfile
import unittest
import zipfile
from pathlib import Path

from tools.pes_model.pes18_edit_data import DATA_HEADER_SIZE, PLAYER_RECORD_SIZE
from tools.pes_model.pes18_edit_payload import EditPayloadError, parse_pes18_edit_payload
from tools.pes_model.pes18_zip_edit_data_audit import MEMBER_PATH, audit_archive
from tools.pes_model.pesx_decryptor import encrypt_fixture


def build_edit_data(player_id=123456, commentary_id=654321, name="PLAYER ONE", print_name="ONE"):
    data = bytearray(DATA_HEADER_SIZE + PLAYER_RECORD_SIZE)
    struct.pack_into("<H", data, 0x60, 1)
    struct.pack_into("<H", data, 0x64, 1)
    offset = DATA_HEADER_SIZE
    struct.pack_into("<II", data, offset, player_id, commentary_id)
    raw_name = name.encode("utf-8")
    raw_print = print_name.encode("utf-8")
    data[offset + 0x34:offset + 0x34 + len(raw_name)] = raw_name
    data[offset + 0x62:offset + 0x62 + len(raw_print)] = raw_print
    return bytes(data)


class EditPayloadFormatTests(unittest.TestCase):
    def test_parses_raw_edit_data_block_without_double_decrypting(self):
        raw = build_edit_data()
        result = parse_pes18_edit_payload(raw)
        self.assertEqual(result["payload_format"], "raw_edit_data_block")
        self.assertEqual(result["edit_data"]["player_count"], 1)
        self.assertEqual(result["edit_data"]["players"][0]["player_id"], 123456)

    def test_falls_back_to_full_pesx_envelope(self):
        raw = build_edit_data(player_id=7654321, name="PLAYER TWO", print_name="TWO")
        encrypted = encrypt_fixture(raw, file_type=b"EDIT", game_version=b"PES 2018")
        result = parse_pes18_edit_payload(encrypted)
        self.assertEqual(result["payload_format"], "encrypted_pesx_file")
        self.assertEqual(result["edit_data"]["players"][0]["player_id"], 7654321)
        self.assertEqual(result["pesx_metadata"]["file_type"], "EDIT")

    def test_reports_both_rejections_without_emitting_records(self):
        with self.assertRaises(EditPayloadError) as caught:
            parse_pes18_edit_payload(b"not an EDIT payload")
        diagnostic = caught.exception.as_dict()
        self.assertTrue(diagnostic["raw_edit_data_error"])
        self.assertTrue(diagnostic["full_pesx_error"])

    def test_audits_zip_member_and_exports_player_rows(self):
        raw = build_edit_data(player_id=24680, name="CALLUM DOYLE", print_name="DOYLE")
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            archive_path = root / "callname.zip"
            with zipfile.ZipFile(archive_path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
                archive.writestr(MEMBER_PATH, raw)
            report = audit_archive(archive_path, root / "out")
            self.assertEqual(report["status"], "parsed")
            self.assertEqual(report["payload_format"], "raw_edit_data_block")
            self.assertEqual(report["edit_data"]["player_count"], 1)
            self.assertTrue((root / "out" / report["players_csv"]).is_file())

    def test_rejects_missing_or_ambiguous_member(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            archive_path = root / "wrong.zip"
            with zipfile.ZipFile(archive_path, "w") as archive:
                archive.writestr("other.bin", b"anything")
            report = audit_archive(archive_path, root / "out")
            self.assertEqual(report["status"], "archive_or_member_rejected")


if __name__ == "__main__":
    unittest.main()
