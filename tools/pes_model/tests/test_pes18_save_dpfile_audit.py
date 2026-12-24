import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_save_dpfile_audit import (
    DP_MAGIC,
    DP_RECORD_SIZE,
    ArchiveAuditError,
    parse_dp_file_list,
    extract_dpfile_list_from_stfs,
    try_parse_x360_identity,
)
from tools.pes_model.pes18_x360_edit_roster import (
    APPEARANCE_ID_OFFSET,
    PLAYER_NAME_OFFSET,
    PLAYER_RECORD_SIZE,
    PLAYER_TABLE_OFFSET,
    SHIRT_NAME_OFFSET,
    TEAM_TABLE_OFFSET, TEAM_NAME_OFFSET, TEAM_SHORT_NAME_OFFSET,
    TEAM_RECORD_SIZE, TEAM_ROSTER_OFFSET, TEAM_ROSTER_RECORD_SIZE,
)


def dp_record(name, priority=7, unknown0=100, unknown1=101, magic=DP_MAGIC):
    raw = bytearray(DP_RECORD_SIZE)
    raw[0:4] = magic.to_bytes(4, "big")
    raw[4:8] = priority.to_bytes(4, "big")
    raw[8:12] = unknown0.to_bytes(4, "big")
    raw[12:16] = unknown1.to_bytes(4, "big")
    encoded = name.encode("latin-1")
    raw[16:16 + min(32, len(encoded))] = encoded[:32]
    return bytes(raw)


def build_tiny_stfs_with_file(path, filename, payload):
    import hashlib
    block0 = bytearray(0x1000)
    block1 = bytearray(0x1000)
    block1[:len(payload)] = payload
    name = filename.encode("ascii")
    entry = bytearray(0x40)
    entry[:len(name)] = name
    entry[0x28] = len(name) | 0x40
    entry[0x29:0x2C] = (1).to_bytes(3, "little")
    entry[0x2F:0x32] = (1).to_bytes(3, "little")
    entry[0x32:0x34] = bytes((255, 255))
    entry[0x34:0x38] = len(payload).to_bytes(4, "big")
    block0[:0x40] = entry

    image = bytearray(0xE000)
    image[0:4] = b"CON "
    image[0x340:0x344] = (0xAD0E).to_bytes(4, "big")
    image[0x344:0x348] = (1).to_bytes(4, "big")
    image[0x348:0x34C] = (1).to_bytes(4, "big")
    image[0x360:0x364] = (0x4A3007D3).to_bytes(4, "big")
    image[0x379] = 0x24
    image[0x37B] = 0
    image[0x37C:0x37E] = (1).to_bytes(2, "little")
    image[0x37E:0x381] = (0).to_bytes(3, "little")
    image[0x395:0x399] = (2).to_bytes(4, "big")

    image[0xB000:0xB014] = hashlib.sha1(block0).digest()
    image[0xB014] = 0
    image[0xB015:0xB018] = (1).to_bytes(3, "big")
    image[0xB018:0xB02C] = hashlib.sha1(block1).digest()
    image[0xB02C] = 0
    image[0xB02D:0xB030] = (0xFFFFFF).to_bytes(3, "big")
    image[0xC000:0xD000] = block0
    image[0xD000:0xE000] = block1
    image[0x32C:0x340] = hashlib.sha1(image[0x344:0xB000]).digest()
    path.write_bytes(image)


def x360_identity_payload():
    data = bytearray(TEAM_ROSTER_OFFSET + TEAM_ROSTER_RECORD_SIZE)
    data[0x60:0x62] = (1).to_bytes(2, "big")
    data[0x64:0x66] = (1).to_bytes(2, "big")
    offset = PLAYER_TABLE_OFFSET
    raw_id = bytes.fromhex("0000005b")
    data[offset:offset + 4] = raw_id
    name = "Xbox Save Player".encode("utf-8")
    shirt = "XBOX PLAYER".encode("utf-8")
    data[offset + PLAYER_NAME_OFFSET:offset + PLAYER_NAME_OFFSET + len(name)] = name
    data[offset + SHIRT_NAME_OFFSET:offset + SHIRT_NAME_OFFSET + len(shirt)] = shirt
    data[offset + APPEARANCE_ID_OFFSET:offset + APPEARANCE_ID_OFFSET + 4] = raw_id

    team = TEAM_TABLE_OFFSET
    data[team:team + 4] = (1).to_bytes(4, "big")
    team_name = b"Test Team"
    data[team + TEAM_NAME_OFFSET:team + TEAM_NAME_OFFSET + len(team_name)] = team_name
    short_name = b"TST"
    data[team + TEAM_SHORT_NAME_OFFSET:team + TEAM_SHORT_NAME_OFFSET + len(short_name)] = short_name

    roster = TEAM_ROSTER_OFFSET
    data[roster:roster + 4] = (1).to_bytes(4, "big")
    data[roster + 4:roster + 8] = raw_id
    data[roster + 0x84] = 10
    assert PLAYER_RECORD_SIZE == 0xBC
    assert TEAM_RECORD_SIZE == 0x1E0
    return bytes(data)


class X360SaveIdentityFallbackTests(unittest.TestCase):
    def test_indexes_x360_identity_after_generic_payload_rejection(self):
        result = try_parse_x360_identity(x360_identity_payload())
        self.assertEqual(result["status"], "parsed")
        report = result["report"]
        self.assertEqual(report["format"], "PES18_X360_EDIT_DATA")
        self.assertEqual(report["header"]["player_count"], 1)
        self.assertEqual(report["players"][0]["name"], "Xbox Save Player")
        self.assertEqual(report["players"][0]["player_id_be_candidate"], 91)
        self.assertIsNone(report["id_endianness"]["selected"])
        self.assertEqual(report["attributes"]["status"], "not_decoded")

    def test_rejects_short_or_wrong_profile_without_emitting_player_rows(self):
        result = try_parse_x360_identity(b"short-data")
        self.assertEqual(result["status"], "rejected")
        self.assertNotIn("report", result)
        self.assertIn("shorter than", result["error"])


class DpFileListTests(unittest.TestCase):

    def test_extracts_actual_dpfilelist_payload_from_con_stfs_wrapper(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            source=root/"DpFileList.con"
            output=root/"DpFileList.raw"
            payload=dp_record("00-ELITTEE_SOOCCER.cpk",priority=42)
            build_tiny_stfs_with_file(source,"DpFileList.bin",payload)
            stfs_report,data=extract_dpfile_list_from_stfs(source,output)
            self.assertEqual(stfs_report["stfs_magic"],"CON ")
            self.assertEqual(stfs_report["inner_path"],"DpFileList.bin")
            self.assertEqual(data,payload)
            self.assertEqual(parse_dp_file_list(data)["entries"][0]["priority"],42)
            self.assertEqual(output.read_bytes(),payload)

    def test_rejects_stfs_wrapper_without_inner_dpfilelist(self):
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            source=root/"wrong.con"
            build_tiny_stfs_with_file(source,"not-dp.bin",dp_record("test.cpk"))
            with self.assertRaisesRegex(Exception,"inner DpFileList.bin"):
                extract_dpfile_list_from_stfs(source,root/"out.bin")


    def test_parses_records_and_empty_padding(self):
        data = dp_record("dt41_eng_all.cpk", priority=10) + bytes(DP_RECORD_SIZE)
        report = parse_dp_file_list(data)
        self.assertEqual(report["active_entry_count"], 1)
        self.assertEqual(report["total_record_slots"], 2)
        self.assertEqual(report["entries"][0]["name"], "dt41_eng_all.cpk")
        self.assertEqual(report["entries"][0]["priority"], 10)

    def test_rejects_bad_magic(self):
        with self.assertRaisesRegex(ArchiveAuditError, "magic"):
            parse_dp_file_list(dp_record("bad.cpk", magic=0x12345678))

    def test_rejects_bad_unknown_fields(self):
        with self.assertRaisesRegex(ArchiveAuditError, "fields"):
            parse_dp_file_list(dp_record("bad.cpk", unknown0=1))

    def test_rejects_unsafe_or_non_cpk_name(self):
        with self.assertRaisesRegex(ArchiveAuditError, "unsafe/non-CPK"):
            parse_dp_file_list(dp_record("../bad.txt"))

    def test_rejects_non_empty_record_after_padding(self):
        data = bytes(DP_RECORD_SIZE) + dp_record("later.cpk")
        with self.assertRaisesRegex(ArchiveAuditError, "after empty padding"):
            parse_dp_file_list(data)

    def test_accepts_zero_padding_after_complete_records(self):
        data = dp_record("dt41_eng_all.cpk") + bytes(32)
        report = parse_dp_file_list(data)
        self.assertEqual(report["active_entry_count"], 1)
        self.assertEqual(report["total_record_slots"], 1)

    def test_rejects_non_zero_trailing_padding(self):
        data = dp_record("dt41_eng_all.cpk") + b"X" + bytes(31)
        with self.assertRaisesRegex(ArchiveAuditError, "non-zero trailing"):
            parse_dp_file_list(data)

    def test_exact_joins_dpfile_entries_to_inner_cpk_names(self):
        import json
        from tools.pes_model.pes18_save_dpfile_audit import compare_dpfile_to_cpk_inventory

        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "cpk-report.json"
            path.write_text(json.dumps({
                "cpks": [
                    {
                        "archive_path": "content/one.cpk",
                        "stfs": {"status": "verified", "inner_cpk_name": "00-ELITTEE_SOOCCER.cpk", "inner_cpk_sha256": "abc"},
                        "inventory_status": "parsed",
                        "cpk_inventory": {"directory_entry_count": 2},
                    }
                ]
            }))
            dp = {
                "entries": [{
                    "record_index": 0,
                    "priority": 5,
                    "name": "00-ELITTEE_SOOCCER.cpk",
                }]
            }
            report = compare_dpfile_to_cpk_inventory(dp, path)
            self.assertEqual(report["matched_dpfile_entries_to_one_package"], 1)
            self.assertEqual(report["dpfile_names_missing_from_cpk_inventory"], [])
            self.assertEqual(report["cpk_packages_not_referenced_by_dpfile"], [])
            self.assertEqual(report["mappings"][0]["inner_cpk_sha256"], "abc")


if __name__ == "__main__":
    unittest.main()
