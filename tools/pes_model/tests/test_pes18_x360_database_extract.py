import unittest

from tools.pes_model.pes18_x360_database_extract import (
    DatabaseExtractError,
    cpk_content_base,
    cpk_entry_absolute_range,
    safe_database_relative_path,
    select_pesdb_bin_entries,
)


class SafeDatabasePathTests(unittest.TestCase):
    def test_accepts_exact_relative_database_path(self):
        self.assertEqual(
            safe_database_relative_path("common/etc/pesdb/Player.bin").as_posix(),
            "common/etc/pesdb/Player.bin",
        )

    def test_rejects_absolute_traversal_and_noncanonical_paths(self):
        for value in (
            "/common/etc/pesdb/Player.bin",
            "../common/etc/pesdb/Player.bin",
            "common/../etc/pesdb/Player.bin",
            "common//etc/pesdb/Player.bin",
            "common/./etc/pesdb/Player.bin",
        ):
            with self.subTest(value=value):
                with self.assertRaises(DatabaseExtractError):
                    safe_database_relative_path(value)


class CpkEntryBoundsTests(unittest.TestCase):
    def test_uses_validated_minimum_content_and_toc_offset_basis(self):
        header = {"ContentOffset": 0x1000, "TocOffset": 0x800}
        entry = {"file_offset": 0x200, "file_size": 0x40, "extract_size": 0x80}
        self.assertEqual(cpk_content_base(header, 0x4000), 0x800)
        self.assertEqual(cpk_entry_absolute_range(header, entry, 0x4000), (0xA00, 0x40, 0x80))

    def test_rejects_missing_and_out_of_bounds_offsets(self):
        with self.assertRaises(DatabaseExtractError):
            cpk_content_base({"ContentOffset": 100}, 1000)
        with self.assertRaises(DatabaseExtractError):
            cpk_entry_absolute_range(
                {"ContentOffset": 900, "TocOffset": 850},
                {"file_offset": 200, "file_size": 100, "extract_size": 100},
                1000,
            )


class DatabasePathSelectionTests(unittest.TestCase):
    def test_selects_all_pesdb_bin_variants_but_not_uniform_team_assets(self):
        rows = [
            {"path": "common/etc/pesdb/Player.Bin"},
            {"path": "common/etc/pesdb/PlayerAssignment.bin"},
            {"path": "common/etc/pesdb/Team.bin"},
            {"path": "common/etc/pesdb/Player4.Bin"},
            {"path": "common/etc/pesdb/Team4.bin"},
            {"path": "common/character0/model/character/uniform/team/1026/Team.bin"},
        ]
        selected = select_pesdb_bin_entries(rows)
        self.assertEqual(
            [path.name for path, _row in selected],
            ["Player.Bin", "PlayerAssignment.bin", "Team.bin", "Player4.Bin", "Team4.bin"],
        )


if __name__ == "__main__":
    unittest.main()
