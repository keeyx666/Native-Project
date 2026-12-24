import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/cpk_archive_batch_audit.py")
SPEC = importlib.util.spec_from_file_location("cpk_archive_batch_audit", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class SevenZipListingTests(unittest.TestCase):
    def test_parses_archive_members_and_multiple_records(self):
        sample = """\
Listing archive: content.rar

--
Path = content.rar
Type = Rar5
Physical Size = 1000

----------
Path = content/00/file.cpk
Folder = -
Size = 1234
Packed Size = 1000
CRC = DEBCDB8E

----------
Path = content/01/readme.txt
Folder = -
Size = 20
Packed Size = 12
CRC = 12345678
"""
        rows = MODULE.parse_slt_listing(sample)
        members = MODULE.cpk_members(rows)

        self.assertEqual(len(rows), 2)
        self.assertEqual(len(members), 1)
        self.assertEqual(members[0]["path"], "content/00/file.cpk")
        self.assertEqual(members[0]["size"], 1234)
        self.assertEqual(members[0]["packed_size"], 1000)
        self.assertEqual(members[0]["archive_crc32"], 0xDEBCDB8E)

    def test_rejects_duplicate_cpk_paths(self):
        rows = [
            {"Path": "content/a.cpk", "Folder": "-", "Size": "10", "CRC": "00000001"},
            {"Path": "content/a.cpk", "Folder": "-", "Size": "10", "CRC": "00000001"},
        ]
        with self.assertRaisesRegex(ValueError, "duplicate CPK"):
            MODULE.cpk_members(rows)

    def test_rejects_path_traversal(self):
        rows = [
            {"Path": "content/../escape.cpk", "Folder": "-", "Size": "10", "CRC": "00000001"},
        ]
        with self.assertRaisesRegex(ValueError, "unsafe archive member path"):
            MODULE.cpk_members(rows)

    def test_rejects_windows_path_separator(self):
        with self.assertRaisesRegex(ValueError, "unsafe archive member path"):
            MODULE.safe_member_path(r"content\escape.cpk")


class DatabasePathSummaryTests(unittest.TestCase):
    def test_keeps_all_directory_rows_and_database_candidates(self):
        report = {
            "header_values": {"TocOffset": 128},
            "tables": [{"name": "CpkHeader"}, {"name": "CpkTocInfo"}],
            "directory_entry_count": 3,
            "directory_entries": [
                {"path": "common/etc/pesdb/Player.bin", "file_size": 100, "extract_size": 100, "file_offset": 1, "id": 1},
                {"path": "common/etc/pesdb/Team.bin", "file_size": 200, "extract_size": 200, "file_offset": 2, "id": 2},
                {"path": "sound/callname/player.acb", "file_size": 300, "extract_size": 300, "file_offset": 3, "id": 3},
            ],
            "database_path_candidate_count": 2,
            "database_path_candidates": [
                {"path": "common/etc/pesdb/Player.bin", "file_size": 100, "extract_size": 100, "file_offset": 1, "id": 1},
                {"path": "common/etc/pesdb/Team.bin", "file_size": 200, "extract_size": 200, "file_offset": 2, "id": 2},
            ],
        }
        summary = MODULE.summarize_inventory(report, lambda path: ["voice"] if "callname" in path else [])
        self.assertEqual(summary["directory_entry_count"], 3)
        self.assertEqual(summary["database_path_candidate_count"], 2)
        self.assertEqual(len(summary["database_path_candidates"]), 2)
        self.assertEqual(len(summary["directory_entries"]), 3)


class InnerCpkInventoryClassificationTests(unittest.TestCase):
    def test_requires_usable_directory_schema_not_only_toc_packet_name(self):
        valid = {
            "directory_entry_count": 4,
            "directory_table_validation": {"usable_table_count": 1},
            "packets": [{"kind": "TOC_HDR", "table_name": "CpkTocInfoEx"}],
        }
        self.assertEqual(MODULE.classify_inner_cpk_inventory(valid), "parsed")

        unresolved_columns = {
            "directory_entry_count": 0,
            "directory_table_validation": {
                "toc_table_count": 1,
                "usable_table_count": 0,
            },
            "packets": [{"kind": "TOC_HDR", "table_name": "CpkTocInfoEx"}],
        }
        self.assertEqual(MODULE.classify_inner_cpk_inventory(unresolved_columns), "partial")

    def test_unresolved_toc_packet_remains_partial(self):
        report = {
            "directory_entry_count": 0,
            "directory_table_validation": {
                "toc_table_count": 0,
                "usable_table_count": 0,
                "unresolved_toc_packets": [{"kind": "TOC_HDR", "status": "unresolved"}],
            },
        }
        self.assertEqual(MODULE.classify_inner_cpk_inventory(report), "partial")


class AuditExitCodeTests(unittest.TestCase):
    def test_partial_inner_cpk_inventory_does_not_block_follow_on_audits(self):
        report = {
            "expected_package_count": 36,
            "listed_package_count": 36,
            "extracted_and_crc_verified_count": 36,
            "stfs_packages_verified_count": 36,
            "inner_cpk_directories_parsed_count": 19,
            "audit_status": "partial",
        }
        self.assertEqual(MODULE.audit_exit_code(report), 0)

    def test_outer_crc_failure_is_still_fatal(self):
        report = {
            "expected_package_count": 36,
            "listed_package_count": 36,
            "extracted_and_crc_verified_count": 35,
            "stfs_packages_verified_count": 36,
        }
        self.assertEqual(MODULE.audit_exit_code(report), 2)

    def test_stfs_failure_is_still_fatal(self):
        report = {
            "expected_package_count": 36,
            "listed_package_count": 36,
            "extracted_and_crc_verified_count": 36,
            "stfs_packages_verified_count": 35,
        }
        self.assertEqual(MODULE.audit_exit_code(report), 2)

    def test_missing_expected_count_is_fatal(self):
        self.assertEqual(MODULE.audit_exit_code({}), 2)

class InventorySummaryTests(unittest.TestCase):
    def test_counts_extensions_and_filename_only_candidates(self):
        report = {
            "header_values": {"TocOffset": 128},
            "tables": [{"name": "CpkHeader"}, {"name": "CpkTocInfo"}],
            "scan_prefix_bytes": 1024,
            "directory_entries": [
                {"path": "sound/callname/player.acb", "file_size": 100, "extract_size": 100, "file_offset": 1, "id": 1},
                {"path": "sound/callname/player.awb", "file_size": 200, "extract_size": 200, "file_offset": 2, "id": 2},
                {"path": "model/player/body.fmdl", "file_size": 300, "extract_size": 300, "file_offset": 3, "id": 3},
            ],
        }

        summary = MODULE.summarize_inventory(
            report,
            lambda path: ["voice"] if "callname" in path else [],
        )

        self.assertEqual(summary["directory_entry_count"], 3)
        self.assertEqual(summary["extension_counts"][".acb"], 1)
        self.assertEqual(summary["extension_counts"][".awb"], 1)
        self.assertEqual(summary["extension_counts"][".fmdl"], 1)
        self.assertEqual(summary["audio_path_candidate_count"], 2)
        self.assertEqual(summary["path_category_counts"], {"voice": 2})
        self.assertEqual(len(summary["directory_entries"]), 3)

    def test_preserves_unresolved_toc_packet_and_utf_layout_diagnostics(self):
        diagnostic = {
            "kind": "TOC_HDR",
            "offset": 2048,
            "status": "unresolved",
            "error": "invalid CRI UTF table in packet b'TOC '",
            "utf_diagnostic": {
                "column_count": 8,
                "descriptor_region_hex": "5a700000145a7d00001c",
            },
        }
        report = {
            "header_values": {"TocOffset": 2048, "TocSize": 147960},
            "tables": [{"name": "CpkHeader"}],
            "packets": [diagnostic],
            "directory_table_validation": {
                "toc_table_count": 0,
                "usable_table_count": 0,
                "unresolved_toc_packets": [diagnostic],
            },
            "directory_entry_count": 0,
            "directory_entries": [],
        }
        summary = MODULE.summarize_inventory(report, lambda path: [])

        self.assertEqual(summary["packets"], [diagnostic])
        self.assertEqual(
            summary["directory_table_validation"]["unresolved_toc_packets"][0]["utf_diagnostic"],
            diagnostic["utf_diagnostic"],
        )


if __name__ == "__main__":
    unittest.main()
