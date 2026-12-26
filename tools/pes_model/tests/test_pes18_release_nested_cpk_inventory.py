import io
import unittest
import zipfile
from unittest.mock import patch

from tools.pes_model.pes18_release_nested_cpk_inventory import (
    _summary_from_cpk_report,
    build_inventory,
    inspect_zip_asset,
)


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
    def test_preserves_complete_emblema_and_kit_visual_directory_indexes(self):
        rows = [
            {"path": "common/render/symbol/club/0001.png", "file_size": 128,
             "extract_size": 128, "file_offset": 2048, "id": 1, "crc": 11},
            {"path": "common/character0/model/character/uniform/shirt_001.model",
             "file_size": 256, "extract_size": 256, "file_offset": 4096,
             "id": 2, "crc": 22},
            {"path": "common/character0/model/character/uniform/shirt_001.dds",
             "file_size": 512, "extract_size": 512, "file_offset": 6144,
             "id": 3, "crc": 33},
        ]
        report = {
            "header_values": {"CpkMode": 1},
            "directory_entry_count": len(rows),
            "directory_table_validation": {"usable_table_count": 1},
            "directory_entries": rows,
        }
        info = zipfile.ZipInfo("PATCH/emblema")
        info.file_size = 1024
        info.CRC = 0

        for group in ("emblema", "kit"):
            with self.subTest(group=group):
                summary = _summary_from_cpk_report(
                    report,
                    info,
                    f"MINI.PATCH.PES18.V1.zip!/PATCH/{group}::{group}.cpk",
                    wrapper_type="stfs_inner_cpk",
                )
                self.assertEqual(summary["visual_source_group"], group)
                self.assertEqual(summary["visual_asset_directory_entry_count"], 3)
                self.assertEqual(
                    [row["path"] for row in summary["visual_asset_directory_entries"]],
                    [row["path"] for row in rows],
                )
                self.assertEqual(
                    summary["visual_asset_directory_entries"][0]["extension"],
                    ".png",
                )
                self.assertEqual(
                    summary["visual_asset_directory_entries"][1]["extension"],
                    ".model",
                )
                self.assertEqual(
                    summary["visual_asset_directory_entries"][2]["extension"],
                    ".dds",
                )

    def test_does_not_label_unrelated_cpk_paths_as_visual_patch_index(self):
        info = zipfile.ZipInfo("PATCH/face")
        info.file_size = 128
        info.CRC = 0
        report = {
            "header_values": {"CpkMode": 1},
            "directory_entry_count": 1,
            "directory_table_validation": {"usable_table_count": 1},
            "directory_entries": [
                {"path": "common/face/face.model", "file_size": 64,
                 "extract_size": 64, "file_offset": 2048, "id": 1}
            ],
        }
        summary = _summary_from_cpk_report(
            report,
            info,
            "MINI.PATCH.PES18.V1.zip!/PATCH/face::face.cpk",
            wrapper_type="stfs_inner_cpk",
        )
        self.assertIsNone(summary["visual_source_group"])
        self.assertEqual(summary["visual_asset_directory_entry_count"], 0)
        self.assertEqual(summary["visual_asset_directory_entries"], [])

    def test_build_inventory_can_select_one_large_patch_asset(self):
        manifest = {
            "tag_name": "leeyx-body-v11",
            "assets": [
                {
                    "name": "MINI.PATCH.PES18.V1.zip",
                    "size": 2_074_976_814,
                    "browser_download_url": "https://github.com/keeyx666/Native-Project/releases/download/tag/MINI.PATCH.PES18.V1.zip",
                },
                {
                    "name": "bahasa_indo.zip",
                    "size": 442_197,
                    "browser_download_url": "https://github.com/keeyx666/Native-Project/releases/download/tag/bahasa_indo.zip",
                },
            ],
        }
        with patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.inspect_zip_asset",
            return_value=({
                "asset": "MINI.PATCH.PES18.V1.zip",
                "status": "complete",
                "zip_member_count": 1,
                "cpk_scanned_count": 1,
                "cpk_parsed_count": 1,
                "cpk_partial_count": 0,
                "cpk_failed_count": 0,
                "cpk_skipped_count": 0,
                "cpk_uncompressed_bytes_budgeted": 1024,
                "inner_cpk_count": 1,
                "inner_cpk_parsed_count": 1,
                "inner_cpk_partial_count": 0,
                "inner_cpk_failed_count": 0,
                "inner_cpk_skipped_count": 0,
                "database_path_candidate_count": 0,
                "database_path_candidates": [],
            }, 1024),
        ) as inspect:
            report = build_inventory(
                manifest,
                {"MINI.PATCH.PES18.V1.zip"},
                max_single_cpk_bytes=512 * 1024 * 1024,
                max_total_cpk_budget_bytes=1024 * 1024 * 1024,
                selected_member_names={"PATCH/face"},
                hash_inner_cpk=True,
            )

        self.assertEqual(report["archive_asset_count"], 1)
        self.assertEqual(report["assets"][0]["asset"], "MINI.PATCH.PES18.V1.zip")
        self.assertEqual(report["status"], "complete")
        self.assertEqual(
            inspect.call_args.kwargs["max_single_cpk_bytes"],
            512 * 1024 * 1024,
        )
        self.assertEqual(
            inspect.call_args.kwargs["selected_member_names"],
            {"PATCH/face"},
        )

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
        cpk_bytes = b"CPK 0123456789abcdef"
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
        self.assertEqual(observed["probe"], b"K 01")
        self.assertGreater(report["http_range_requests"], 0)

    def test_scans_explicitly_selected_extensionless_stfs_payload(self):
        cpk_bytes = b"CPK " + bytes(range(1, 80))
        stfs_bytes = b"CON " + bytes(256)
        archive_bytes = make_zip("PATCH/face", stfs_bytes)
        observed = {}

        class ExtensionlessFaceStfsPackage:
            def __init__(self, path):
                self.magic = "CON "
                self.title_id = 0x4A3007D3
                self.content_type = 1
                self.layout = "persistent"
                self.display_name = "PES18 MINI Patch Face"
                self.entries = [{
                    "name": "eface.cpk",
                    "directory": False,
                    "size": len(cpk_bytes),
                }]

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

            def read_entry_range(self, entry, offset, length):
                observed.setdefault("ranges", []).append((offset, length))
                return cpk_bytes[offset:offset + length]

            def hash_entry(self, entry):
                observed["hash_entry_name"] = entry["name"]
                return {
                    "size": len(cpk_bytes),
                    "sha256": "verified-inner-cpk-sha256",
                    "crc32": "1234ABCD",
                    "blocks_read": 1,
                }

        def fake_inventory(read_at, file_size, display_name):
            observed["inner_name"] = display_name
            observed["magic"] = read_at(0, 4)
            return {
                "header_values": {"CpkMode": 3},
                "directory_entry_count": 3,
                "directory_table_validation": {"usable_table_count": 1},
                "database_path_candidate_count": 0,
                "database_path_candidates": [],
                "packets": [{"kind": "TOC_HDR", "table_name": "CpkTocInfoEx"}],
                "limitations": ["metadata only"],
            }

        with self._patch_range_source(archive_bytes), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.StfsPackage",
            ExtensionlessFaceStfsPackage,
        ), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.inventory_cpk_reader",
            side_effect=fake_inventory,
        ):
            report, used = inspect_zip_asset(
                "https://github.com/keeyx666/Native-Project/releases/download/tag/patch.zip",
                "MINI.PATCH.PES18.V1.zip",
                len(archive_bytes),
                max_single_cpk_bytes=1024,
                remaining_budget_bytes=1024,
                selected_member_names={"PATCH/face"},
                hash_inner_cpk=True,
            )

        member = report["members"][0]
        self.assertEqual(report["status"], "complete")
        self.assertTrue(member["member"].endswith("!/PATCH/face"))
        self.assertEqual(member["wrapper_type"], "stfs")
        self.assertEqual(member["inner_cpk_name"], "eface.cpk")
        self.assertEqual(member["inner_cpk_parsed_count"], 1)
        self.assertEqual(
            member["inner_cpk_reports"][0]["inner_cpk_full_hash"]["sha256"],
            "verified-inner-cpk-sha256",
        )
        self.assertEqual(observed["hash_entry_name"], "eface.cpk")
        self.assertTrue(observed["ranges"])
        self.assertEqual(observed["magic"], b"CPK ")
        self.assertEqual(used, len(stfs_bytes))

    def test_rejects_missing_explicit_zip_member(self):
        archive_bytes = make_zip("PATCH/kit", b"CON " + bytes(256))
        with self._patch_range_source(archive_bytes), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.inventory_cpk_reader"
        ) as inventory:
            report, _ = inspect_zip_asset(
                "https://github.com/keeyx666/Native-Project/releases/download/tag/patch.zip",
                "MINI.PATCH.PES18.V1.zip",
                len(archive_bytes),
                max_single_cpk_bytes=1024,
                remaining_budget_bytes=1024,
                selected_member_names={"PATCH/face"},
            )
        self.assertEqual(report["status"], "partial")
        self.assertEqual(report["cpk_failed_count"], 1)
        self.assertEqual(report["members"][0]["status"], "failed")
        inventory.assert_not_called()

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

    def test_scans_stfs_wrapped_cpk_with_verified_inner_range_reads(self):
        cpk_bytes = b"CPK " + bytes(range(1, 80))
        stfs_bytes = b"CON " + bytes(256)
        archive_bytes = make_zip("nested/ONFIRE19.cpk", stfs_bytes)
        observed = {}

        class FakeStfsPackage:
            def __init__(self, path):
                self.path = path
                self.magic = "CON "
                self.title_id = 0x4A3007D3
                self.content_type = 1
                self.layout = "persistent"
                self.display_name = "PES 2018 DLC"
                self.entries = [{
                    "name": "ONFIRE19.cpk",
                    "directory": False,
                    "size": len(cpk_bytes),
                }]

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

            def read_entry_range(self, entry, offset, length):
                observed.setdefault("inner_ranges", []).append((offset, length))
                return cpk_bytes[offset:offset + length]

        def fake_inventory(read_at, file_size, display_name):
            observed["inner_size"] = file_size
            observed["inner_display_name"] = display_name
            observed["inner_magic"] = read_at(0, 4)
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
            "tools.pes_model.pes18_release_nested_cpk_inventory.StfsPackage",
            FakeStfsPackage,
        ), patch(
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

        member = report["members"][0]
        self.assertEqual(report["status"], "complete")
        self.assertEqual(report["cpk_parsed_count"], 1)
        self.assertEqual(report["database_path_candidate_count"], 1)
        self.assertEqual(member["wrapper_type"], "stfs")
        self.assertEqual(member["container"]["stfs_magic"], "CON ")
        self.assertEqual(member["inner_cpk_size_bytes"], len(cpk_bytes))
        self.assertEqual(observed["inner_magic"], b"CPK ")
        self.assertEqual(observed["inner_display_name"], "patch.zip!/nested/ONFIRE19.cpk::ONFIRE19.cpk")
        self.assertTrue(observed["inner_ranges"])
        self.assertEqual(used, len(stfs_bytes))

    def test_rejects_stfs_wrapper_with_wrong_pes18_title_id(self):
        stfs_bytes = b"CON " + bytes(256)
        archive_bytes = make_zip("nested/NOT_PES18.cpk", stfs_bytes)

        class WrongTitleStfsPackage:
            def __init__(self, path):
                self.magic = "CON "
                self.title_id = 0x12345678
                self.content_type = 1
                self.entries = [{
                    "name": "NOT_PES18.cpk",
                    "directory": False,
                    "size": 16,
                }]

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

        with self._patch_range_source(archive_bytes), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.StfsPackage",
            WrongTitleStfsPackage,
        ), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.inventory_cpk_reader"
        ) as inventory:
            report, used = inspect_zip_asset(
                "https://github.com/keeyx666/Native-Project/releases/download/tag/patch.zip",
                "patch.zip",
                len(archive_bytes),
                max_single_cpk_bytes=1024,
                remaining_budget_bytes=1024,
            )

        self.assertEqual(report["status"], "partial")
        self.assertEqual(report["cpk_failed_count"], 1)
        self.assertIn("wrong PES18 title ID", report["members"][0]["error"])
        self.assertEqual(used, len(stfs_bytes))
        inventory.assert_not_called()

    def test_scans_stfs_package_with_one_cpk_and_companion_file(self):
        cpk_bytes = b"CPK " + bytes(range(1, 80))
        stfs_bytes = b"CON " + bytes(256)
        archive_bytes = make_zip("nested/ONFIRE19.cpk", stfs_bytes)
        observed = {}

        class CompanionFileStfsPackage:
            def __init__(self, path):
                self.magic = "CON "
                self.title_id = 0x4A3007D3
                self.content_type = 1
                self.layout = "persistent"
                self.display_name = "PES 2018 DLC"
                self.entries = [
                    {"name": "metadata.bin", "directory": False, "size": 4},
                    {"name": "ONFIRE19.cpk", "directory": False, "size": len(cpk_bytes)},
                ]

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

            def read_entry_range(self, entry, offset, length):
                observed["selected_entry"] = entry["name"]
                return cpk_bytes[offset:offset + length]

        def fake_inventory(read_at, file_size, display_name):
            observed["inner_magic"] = read_at(0, 4)
            return {
                "header_values": {"CpkMode": 3},
                "directory_entry_count": 1,
                "directory_table_validation": {"usable_table_count": 1},
                "database_path_candidate_count": 0,
                "database_path_candidates": [],
                "packets": [{"kind": "TOC_HDR", "table_name": "CpkTocInfo"}],
                "limitations": ["metadata only"],
            }

        with self._patch_range_source(archive_bytes), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.StfsPackage",
            CompanionFileStfsPackage,
        ), patch(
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

        member = report["members"][0]
        self.assertEqual(report["status"], "complete")
        self.assertEqual(member["wrapper_type"], "stfs")
        self.assertEqual(member["container"]["package_file_count"], 2)
        self.assertEqual(member["container"]["non_cpk_files"], [{"name": "metadata.bin", "size_bytes": 4}])
        self.assertEqual(observed["selected_entry"], "ONFIRE19.cpk")
        self.assertEqual(observed["inner_magic"], b"CPK ")
        self.assertEqual(used, len(stfs_bytes))

    def test_scans_each_cpk_in_multi_cpk_stfs_package(self):
        cpk_payloads = {
            "one.cpk": b"CPK " + bytes(range(1, 80)),
            "two.cpk": b"CPK " + bytes(range(80, 160)),
        }
        stfs_bytes = b"CON " + bytes(256)
        archive_bytes = make_zip("nested/DUAL.cpk", stfs_bytes)
        observed = {"entries": [], "display_names": []}

        class MultiCpkStfsPackage:
            def __init__(self, path):
                self.magic = "CON "
                self.title_id = 0x4A3007D3
                self.content_type = 1
                self.layout = "persistent"
                self.display_name = "PES 2018 Dual CPK DLC"
                self.entries = [
                    {"name": name, "directory": False, "size": len(payload)}
                    for name, payload in cpk_payloads.items()
                ]

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

            def read_entry_range(self, entry, offset, length):
                name = entry["name"]
                observed["entries"].append(name)
                return cpk_payloads[name][offset:offset + length]

        def fake_inventory(read_at, file_size, display_name):
            observed["display_names"].append(display_name)
            magic = read_at(0, 4)
            self.assertEqual(magic, b"CPK ")
            has_player_table = display_name.endswith("::one.cpk")
            candidates = ([{
                "path": "common/etc/pesdb/Player.bin",
                "file_size": 128,
                "extract_size": 128,
                "file_offset": 4096,
                "id": 1,
            }] if has_player_table else [])
            return {
                "header_values": {"CpkMode": 3},
                "directory_entry_count": 1,
                "directory_table_validation": {"usable_table_count": 1},
                "database_path_candidate_count": len(candidates),
                "database_path_candidates": candidates,
                "packets": [{"kind": "TOC_HDR", "table_name": "CpkTocInfo"}],
                "limitations": ["metadata only"],
            }

        with self._patch_range_source(archive_bytes), patch(
            "tools.pes_model.pes18_release_nested_cpk_inventory.StfsPackage",
            MultiCpkStfsPackage,
        ), patch(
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

        member = report["members"][0]
        self.assertEqual(report["status"], "complete")
        self.assertEqual(report["cpk_parsed_count"], 1)
        self.assertEqual(report["inner_cpk_count"], 2)
        self.assertEqual(report["inner_cpk_parsed_count"], 2)
        self.assertEqual(report["database_path_candidate_count"], 1)
        self.assertEqual(member["wrapper_type"], "stfs")
        self.assertEqual(member["container"]["inner_cpk_count"], 2)
        self.assertEqual(
            [row["member"] for row in member["inner_cpk_reports"]],
            [
                "patch.zip!/nested/DUAL.cpk::one.cpk",
                "patch.zip!/nested/DUAL.cpk::two.cpk",
            ],
        )
        self.assertEqual(observed["entries"], ["one.cpk", "two.cpk"])
        self.assertEqual(len(observed["display_names"]), 2)
        self.assertEqual(used, len(stfs_bytes))


if __name__ == "__main__":
    unittest.main()
