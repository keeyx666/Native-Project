import struct
import unittest

from tools.pes_model.pes18_save_dpfile_audit import (
    DP_MAGIC,
    DP_RECORD_SIZE,
    ArchiveAuditError,
    parse_dp_file_list,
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


class DpFileListTests(unittest.TestCase):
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


if __name__ == "__main__":
    unittest.main()
