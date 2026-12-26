import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_stadium_database_audit import (
    StadiumDatabaseAuditError,
    parse_stadium_bin,
    parse_stadium_order_bin,
    parse_stadium_order_confederation_bin,
    build_report,
)


def fixed_text(value: str, width: int) -> bytes:
    raw = value.encode("utf-8")
    if len(raw) >= width:
        raise ValueError("fixture too long")
    return raw + b"\0" * (width - len(raw))


def stadium_record(stadium_id=1, class_code=512, localized="ジュゼッペ・メアッツァ",
                   english="Giuseppe Meazza", slug="GIUSEPPE_MEAZZA"):
    return (
        b"\x13\x89\x26\xB8"
        + struct.pack(">HH", stadium_id, class_code)
        + fixed_text(localized, 121)
        + fixed_text(english, 121)
        + fixed_text(slug, 22)
    )


class StadiumDatabaseAuditTests(unittest.TestCase):
    def test_parses_fixed_stadium_record_with_three_utf8_names(self):
        parsed = parse_stadium_bin(stadium_record())
        self.assertEqual(parsed["record_size_bytes"], 272)
        self.assertEqual(parsed["record_count"], 1)
        row = parsed["rows"][0]
        self.assertEqual(row["stadium_id"], 1)
        self.assertEqual(row["opaque_class_code_u16be"], 512)
        self.assertEqual(row["name_localized"], "ジュゼッペ・メアッツァ")
        self.assertEqual(row["name_english"], "Giuseppe Meazza")
        self.assertEqual(row["slug"], "GIUSEPPE_MEAZZA")

    def test_stadium_ids_must_be_unique_and_increasing(self):
        first = stadium_record(1)
        duplicate = stadium_record(1, english="Duplicate")
        with self.assertRaisesRegex(StadiumDatabaseAuditError, "duplicate"):
            parse_stadium_bin(first + duplicate)
        descending = stadium_record(2) + stadium_record(1)
        with self.assertRaisesRegex(StadiumDatabaseAuditError, "strictly increasing"):
            parse_stadium_bin(descending)

    def test_stadium_fixed_text_requires_zero_padding_and_valid_utf8(self):
        bad_padding = bytearray(stadium_record())
        bad_padding[8 + len("ジュゼッペ・メアッツァ".encode("utf-8")) + 1] = 0x41
        with self.assertRaisesRegex(StadiumDatabaseAuditError, "non-zero padding"):
            parse_stadium_bin(bytes(bad_padding))
        bad_utf8 = bytearray(stadium_record())
        bad_utf8[8:10] = b"\xFF\xFE"
        with self.assertRaisesRegex(StadiumDatabaseAuditError, "invalid UTF-8"):
            parse_stadium_bin(bytes(bad_utf8))

    def test_stadium_bin_rejects_partial_records(self):
        with self.assertRaisesRegex(StadiumDatabaseAuditError, "multiple of 272"):
            parse_stadium_bin(stadium_record() + b"x")

    def test_stadium_order_maps_to_known_stadium_ids(self):
        rows = struct.pack(">HHI", 1, 1, 54) + struct.pack("<I", 0)  # replaced below
        row = struct.pack(">HH", 1, 1) + (54).to_bytes(4, "little")
        parsed = parse_stadium_order_bin(row, {1})
        self.assertEqual(parsed["rows"][0]["order_rank"], 1)
        self.assertEqual(parsed["rows"][0]["stadium_id"], 1)
        self.assertEqual(parsed["rows"][0]["opaque_associated_code_u32le"], 54)

    def test_stadium_order_rejects_unknown_ids_and_duplicate_rank(self):
        row_a = struct.pack(">HH", 1, 1) + (54).to_bytes(4, "little")
        row_b = struct.pack(">HH", 1, 2) + (50).to_bytes(4, "little")
        with self.assertRaisesRegex(StadiumDatabaseAuditError, "not present"):
            parse_stadium_order_bin(row_a, {2})
        with self.assertRaisesRegex(StadiumDatabaseAuditError, "duplicate order rank"):
            parse_stadium_order_bin(row_a + row_b, {1, 2})

    def test_confederation_order_maps_to_known_ids_and_requires_zero_reserved(self):
        row = struct.pack(">4H", 1, 1, 516, 0)
        parsed = parse_stadium_order_confederation_bin(row, {1})
        self.assertEqual(parsed["rows"][0]["opaque_association_code_u16be"], 516)
        bad_reserved = struct.pack(">4H", 1, 1, 516, 1)
        with self.assertRaisesRegex(StadiumDatabaseAuditError, "reserved"):
            parse_stadium_order_confederation_bin(bad_reserved, {1})

    def test_confederation_zero_stadium_is_an_explicit_unassigned_sentinel(self):
        row = struct.pack(">4H", 0, 1, 0, 0)
        parsed = parse_stadium_order_confederation_bin(row, {1, 2})
        self.assertEqual(parsed["rows"][0]["stadium_id"], 0)
        self.assertEqual(parsed["rows"][0]["opaque_association_code_u16be"], 0)

    def test_end_to_end_report_validates_name_joins_and_keeps_team_schema_open(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "Stadium.bin").write_bytes(stadium_record())
            (root / "StadiumOrder.bin").write_bytes(
                struct.pack(">HH", 1, 1) + (54).to_bytes(4, "little")
            )
            (root / "StadiumOrderInConfederation.bin").write_bytes(
                struct.pack(">4H", 1, 1, 516, 0)
            )
            (root / "Team.bin").write_bytes(bytes(168 * 2))
            report = build_report(root)
            self.assertEqual(report["status"], "structured_stadium_records_validated")
            self.assertEqual(report["stadium_order_table"]["rows"][0]["stadium_name_english"], "Giuseppe Meazza")
            self.assertEqual(report["sources"]["Team.bin"]["candidate_record_count"], 2)
            self.assertFalse(report["validated_gates"]["team_schema_validated"])


if __name__ == "__main__":
    unittest.main()
