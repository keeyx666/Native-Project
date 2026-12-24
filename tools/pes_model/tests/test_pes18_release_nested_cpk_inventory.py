import io
import unittest
import zipfile
from unittest.mock import patch

from tools.pes_model.pes18_release_nested_cpk_inventory import inspect_zip_asset


class FakeResponse:
    def __init__(self, payload, content_range, status=206):
        self.payload = payload
        self.status = status
        self.headers = {"Content-Range": content_range}

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, tb):
        return False

    def read(self):
        return self.payload

    def getcode(self):
        return self.status


def make_zip(member_name: str, payload: bytes) -> bytes:
    target = io.BytesIO()
    with zipfile.ZipFile(target, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        archive.writestr(member_name, payload)
    return target.getvalue()


class NestedCpkReleaseInventoryTests(unittest.TestCase):
    def _patch_range_source(self, archive_bytes):
        def fake_urlopen(request, timeout):
            value = request.get_header("Range")
            start_text, end_text = value.removeprefix("bytes=").split("-")
            start, end = int(start_text), int(end_text)
            return FakeResponse(
                archive_bytes[start:end + 1],
                f"bytes {start}-{end}/{len(archive_bytes)}",
            )
        return patch(
            "tools.pes_model.pes18_release_zip_metadata_inventory.urlopen",
            side_effect=fake_urlopen,
        )

    def test_scans_deflated_nested_cpk_toc_without_extracting_payload_entries(self):
        cpk_bytes = b"0123456789abcdef"
        archive_bytes = make_zip("patch/ONFIRE01.cpk", cpk_bytes)
        observed = {}

        def fake_inventory(read_at, file_size, display_name):
            observed["size"] = file_size
            observed["display_name"] = display_name
            observed["probe"] = read_at(2, 4)
            return {
                "header_values": {"CpkMode": 3},
                "directory_entry_count": 1,
                "directory_table_validation": {"usable_table_count": 1},
                "database_path_candidate_count": 1,
                "database_path_candidates": [{
                    "path": "common/etc/pesdb/Player.bin",
                    "file_size": 128,
                    "extract_size": 128,
                    "file_offset": 4096,
                    "id": 1,
                }],
                "packets": [{"kind": "TOC_HDR", "table_name": "CpkTocInfo"}],
                "limitations": ["metadata only"],
            }

        with self._patch_range_source(archive_bytes), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.inventory_cpk_reader",
            side_effect=fake_inventory,
        ):
            report, used = inspect_zip_asset(
                "https://github.com/keeyx666/Native-Project/releases/download/tag/patch.zip",
                "patch.zip",
                len(archive_bytes),
                max_single_cpk_bytes=1024,
                remaining_budget_bytes=1024,
            )

        self.assertEqual(report["status"], "complete")
        self.assertEqual(report["cpk_scanned_count"], 1)
        self.assertEqual(report["database_path_candidate_count"], 1)
        self.assertEqual(report["database_path_candidates"][0]["path"], "common/etc/pesdb/Player.bin")
        self.assertEqual(used, len(cpk_bytes))
        self.assertEqual(observed["size"], len(cpk_bytes))
        self.assertEqual(observed["display_name"], "patch.zip!/patch/ONFIRE01.cpk")
        self.assertEqual(observed["probe"], b"2345")
        self.assertGreater(report["http_range_requests"], 0)

    def test_skips_nested_cpk_above_explicit_size_budget(self):
        cpk_bytes = b"x" * 32
        archive_bytes = make_zip("large/ONFIRE02.cpk", cpk_bytes)

        with self._patch_range_source(archive_bytes), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.inventory_cpk_reader"
        ) as inventory:
            report, used = inspect_zip_asset(
                "https://github.com/keeyx666/Native-Project/releases/download/tag/patch.zip",
                "patch.zip",
                len(archive_bytes),
                max_single_cpk_bytes=16,
                remaining_budget_bytes=1024,
            )

        self.assertEqual(report["status"], "partial")
        self.assertEqual(report["cpk_scanned_count"], 0)
        self.assertEqual(report["cpk_skipped_count"], 1)
        self.assertEqual(report["members"][0]["status"], "skipped_single_cpk_size_limit")
        self.assertEqual(used, 0)
        inventory.assert_not_called()


if __name__ == "__main__":
    unittest.main()
