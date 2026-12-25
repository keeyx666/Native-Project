import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from tools.pes_model.pes18_nested_cpk_directory_inventory import (
    NestedCpkInventoryError,
    inventory_nested_cpk_entries,
    safe_entry_path,
)


class NestedCpkDirectoryInventoryTests(unittest.TestCase):
    def _outer_source(self, *, nested_offset=64, nested_size=32, prefix=b"CPK "):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        path = Path(temp.name) / "dt36_x36.cpk"
        payload = bytearray(256)
        payload[nested_offset:nested_offset + 4] = prefix
        path.write_bytes(payload)
        outer_inventory = {
            "size_bytes": len(payload),
            "sha256": "outer-test-sha",
            "verified_source_sha256": "outer-verified-sha",
            "header_values": {
                # The file offset is relative to min(ContentOffset, TocOffset).
                "ContentOffset": 128,
                "TocOffset": 16,
            },
            "directory_entries": [{
                "path": "common/character0/model/character/face/real/100117.cpk",
                "id": 117,
                "file_size": nested_size,
                "extract_size": nested_size,
                "file_offset": nested_offset - 16,
                "crc": None,
            }],
        }
        return path, outer_inventory, Path(temp.name) / "nested-report.json"

    def _fake_nested_inventory(self, read_at, file_size, display_name):
        self.assertEqual(file_size, 32)
        self.assertEqual(read_at(0, 4), b"CPK ")
        return {
            "header_values": {
                "CpkMode": 3, "Files": 3, "ContentOffset": 4096,
                "TocOffset": 1024, "TocSize": 256,
                "EnableFileCrc": None, "EnableTocCrc": None,
            },
            "directory_entry_count": 3,
            "directory_table_validation": {
                "usable_table_count": 1,
                "tables": [{"table_name": "CpkTocInfo", "usable_directory_table": True}],
            },
            "extension_counts": {".model": 2, ".mtl": 1, ".dds": 3, ".bin": 1},
            "directory_entries": [
                {
                    "path": "face_high_x360.model", "file_size": 256,
                    "extract_size": 256, "file_offset": 8192, "id": 9, "crc": 0xAABBCCDD,
                },
                {
                    "path": "motion_candidate.bin", "file_size": 48,
                    "extract_size": 48, "file_offset": 8448, "id": 10, "crc": 0x11223344,
                },
                {"path": "textures/face.dds", "file_size": 1024},
            ],
            "packets": [{"kind": "TOC_HDR", "table_name": "CpkTocInfo", "row_count": 3}],
            "limitations": ["directory metadata only"],
        }

    def test_scans_nested_cpk_at_content_base_offset_and_reports_extensions(self):
        path, inventory, output = self._outer_source(nested_offset=64)
        with patch(
            "tools.pes_model.pes18_nested_cpk_directory_inventory.inventory_cpk_reader",
            side_effect=self._fake_nested_inventory,
        ):
            report = inventory_nested_cpk_entries(path, inventory, output)

        row = report["entries"][0]
        self.assertEqual(row["status"], "parsed")
        self.assertEqual(row["outer_absolute_offset"], 64)
        self.assertEqual(row["asset_candidates"][0]["path"], "face_high_x360.model")
        self.assertEqual(row["asset_candidates"][0]["file_offset_relative"], 8192)
        self.assertEqual(row["asset_candidates"][0]["toc_crc"], 0xAABBCCDD)
        self.assertEqual(report["source"]["sha256"], "outer-verified-sha")
        self.assertEqual(
            report["source"]["sha256_verification"], "verified_by_workflow_source_pin"
        )
        self.assertEqual(row["candidate_counts"]["model"], 2)
        self.assertEqual(row["candidate_counts"]["animation_named"], 0)
        self.assertEqual(row["path_candidates"]["model"], ["face_high_x360.model"])
        self.assertEqual(report["summary"]["parsed_cpk_count"], 1)
        self.assertTrue(output.is_file())
        saved = json.loads(output.read_text())
        self.assertEqual(saved["format"], "keeyx-pes18-nested-cpk-directory-inventory-v1")

    def test_rejects_traversal_in_outer_toc_path(self):
        path, inventory, output = self._outer_source()
        inventory["directory_entries"][0]["path"] = "../outside/child.cpk"
        with self.assertRaisesRegex(NestedCpkInventoryError, "unsafe nested CPK path"):
            inventory_nested_cpk_entries(path, inventory, output)

    def test_unsupported_nested_signature_is_reported_not_decoded(self):
        path, inventory, output = self._outer_source(prefix=b"NOPE")
        report = inventory_nested_cpk_entries(path, inventory, output)
        self.assertEqual(report["entries"][0]["status"], "unsupported_nested_signature")
        self.assertEqual(report["summary"]["parsed_cpk_count"], 0)

    def test_size_limit_is_visible_and_does_not_read_nested_payload(self):
        path, inventory, output = self._outer_source(nested_size=32)
        with patch(
            "tools.pes_model.pes18_nested_cpk_directory_inventory.inventory_cpk_reader"
        ) as reader:
            report = inventory_nested_cpk_entries(
                path, inventory, output, max_single_cpk_bytes=16
            )
        self.assertEqual(
            report["entries"][0]["status"], "skipped_single_cpk_size_limit"
        )
        reader.assert_not_called()

    def test_rejects_unsafe_entry_path_helper(self):
        with self.assertRaises(NestedCpkInventoryError):
            safe_entry_path("C:/absolute/path.cpk")
        with self.assertRaises(NestedCpkInventoryError):
            safe_entry_path("folder\\..\\child.cpk")


if __name__ == "__main__":
    unittest.main()
