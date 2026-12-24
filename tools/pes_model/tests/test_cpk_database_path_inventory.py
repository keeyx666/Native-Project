import json
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.cpk_database_path_inventory import build_inventory


def write_report(root: Path, name: str, entries, *, has_toc=True, table_columns=None):
    columns = table_columns or ["DirName", "FileName", "FileSize", "ExtractSize", "FileOffset"]
    tables = [{"name": "CpkHeader", "row_count": 1, "columns": ["CpkMode", "TocOffset"]}]
    packets = [{"kind": "CPK_HDR", "table_name": "CpkHeader"}]
    if has_toc:
        tables.append({"name": "CpkTocInfo", "row_count": len(entries), "columns": columns})
        packets.append({"kind": "TOC_HDR", "table_name": "CpkTocInfo"})
    report = {
        "file": name,
        "size_bytes": 4096,
        "sha256": "0" * 64,
        "scan_prefix_bytes": 4096,
        "header_values": {"CpkMode": 3, "TocOffset": 256},
        "packets": packets,
        "tables": tables,
        "directory_entry_count": len(entries),
        "directory_entries": entries,
    }
    (root / f"{name}.json").write_text(json.dumps(report), encoding="utf-8")


class CpkDatabasePathInventoryTests(unittest.TestCase):
    def test_finds_exact_player_team_assignment_and_appearance_candidates(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            assets = root / "assets.txt"
            assets.write_text("dt32_x36.cpk\n", encoding="utf-8")
            write_report(root, "dt32_x36.cpk", [
                {"path": "common/etc/pesdb/Player.bin", "file_size": 1000, "extract_size": 1000, "file_offset": 10, "id": 1},
                {"path": "common/etc/pesdb/Team.bin", "file_size": 200, "extract_size": 200, "file_offset": 20, "id": 2},
                {"path": "common/etc/pesdb/PlayerAssignment.bin", "file_size": 300, "extract_size": 300, "file_offset": 30, "id": 3},
                {"path": "common/character0/model/character/appearance/PlayerAppearance.bin", "file_size": 400, "extract_size": 400, "file_offset": 40, "id": 4},
                {"path": "common/character0/model/character/uniform/team/1026/1026_DEF_1st_realUni.bin", "file_size": 500, "extract_size": 500, "file_offset": 50, "id": 5},
            ])
            report = build_inventory(root, assets)

            self.assertEqual(report["status"], "complete")
            self.assertEqual(report["expected_asset_count"], 1)
            self.assertEqual(report["directory_schema_resolved_count"], 1)
            self.assertEqual(report["database_candidate_count"], 4)
            self.assertEqual(
                {row["path"] for row in report["database_candidates"]},
                {
                    "common/etc/pesdb/Player.bin",
                    "common/etc/pesdb/Team.bin",
                    "common/etc/pesdb/PlayerAssignment.bin",
                    "common/character0/model/character/appearance/PlayerAppearance.bin",
                },
            )

    def test_valid_toc_with_no_known_database_name_is_complete_but_has_zero_candidates(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            assets = root / "assets.txt"
            assets.write_text("dt36_x36.cpk\n", encoding="utf-8")
            write_report(root, "dt36_x36.cpk", [
                {"path": "common/character0/model/character/uniform/team/1026/1026_DEF_1st_realUni.bin"},
                {"path": "sound/callname/player.acb"},
            ])
            report = build_inventory(root, assets)

            self.assertEqual(report["status"], "complete")
            self.assertEqual(report["database_candidate_count"], 0)
            self.assertEqual(report["directory_schema_unresolved_count"], 0)

    def test_valid_toc_with_no_directory_rows_remains_partial(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            assets = root / "assets.txt"
            assets.write_text("dt35_x36.cpk\\n", encoding="utf-8")
            write_report(root, "dt35_x36.cpk", [])
            report = build_inventory(root, assets)

            self.assertEqual(report["status"], "partial")
            self.assertEqual(report["directory_schema_resolved_count"], 0)
            self.assertEqual(report["unresolved_assets"], ["dt35_x36.cpk"])
            self.assertEqual(report["database_candidate_count"], 0)

    def test_unresolved_toc_does_not_allow_a_negative_database_claim(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            assets = root / "assets.txt"
            assets.write_text("dt32_x36.cpk\ndt33_x36.cpk\n", encoding="utf-8")
            write_report(root, "dt32_x36.cpk", [], has_toc=False)
            # The second expected report is absent.
            report = build_inventory(root, assets)

            self.assertEqual(report["status"], "partial")
            self.assertEqual(report["database_candidate_count"], 0)
            self.assertEqual(
                report["unresolved_assets"],
                ["dt32_x36.cpk", "dt33_x36.cpk"],
            )

    def test_toc_table_missing_required_columns_remains_unresolved(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            assets = root / "assets.txt"
            assets.write_text("dt34_x36.cpk\n", encoding="utf-8")
            write_report(
                root,
                "dt34_x36.cpk",
                [{"path": "common/etc/pesdb/Player.bin"}],
                table_columns=["DirName", "ExtractSize", "FileOffset"],
            )
            report = build_inventory(root, assets)

            self.assertEqual(report["status"], "partial")
            self.assertEqual(report["directory_schema_resolved_count"], 0)
            self.assertEqual(report["database_candidate_count"], 0)
            self.assertEqual(report["database_candidates"], [])


if __name__ == "__main__":
    unittest.main()
