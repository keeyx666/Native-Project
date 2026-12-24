import unittest

from tools.pes_model.pes18_x360_database_extract import (
    DatabaseExtractError,
    cri_crc32,
    cpk_content_base,
    cpk_crc_metadata,
    cpk_entry_absolute_range,
    cpk_entry_offset_candidates,
    safe_database_relative_path,
    select_pesdb_bin_entries,
)


class CriCrc32Tests(unittest.TestCase):
    def test_matches_cri_cpk_crc_algorithm_and_empty_payload_sentinel(self):
        self.assertEqual(cri_crc32(b""), 0xFFFFFFFE)
        self.assertEqual(cri_crc32(b"abc"), 0xFC9392D9)
        self.assertEqual(cri_crc32(b"Player database sample"), 0xA797AF9B)


class CpkCrcMetadataTests(unittest.TestCase):
    def test_reports_crc_control_fields_and_hashes_binary_crc_table(self):
        metadata = cpk_crc_metadata({
            "ContentOffset": 0x800,
            "ContentSize": 0x1000,
            "TocOffset": 0x2000,
            "TocSize": 0x400,
            "EnableFileCrc": 1,
            "CrcMode": 0,
            "CrcTable": b"\x01\x02\x03",
        })
        self.assertEqual(metadata["EnableFileCrc"], 1)
        self.assertEqual(metadata["CrcMode"], 0)
        self.assertEqual(metadata["ContentOffset"], 0x800)
        self.assertEqual(metadata["CrcTable"]["length"], 3)
        self.assertEqual(metadata["CrcTable"]["prefix_hex"], "010203")
        self.assertEqual(
            metadata["CrcTable"]["sha256"],
            "039058c6f2c0cb492c533b0a4d14ef77cc0f78abccced5287d84a1a2011cfb81",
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


class CpkOffsetCandidateTests(unittest.TestCase):
    def test_returns_bounded_offset_interpretations_without_guessing(self):
        header = {"ContentOffset": 2048, "TocOffset": 45476352}
        entry = {"file_offset": 42956288, "file_size": 936932, "extract_size": 936932}
        self.assertEqual(
            cpk_entry_offset_candidates(header, entry, 45491576),
            [
                ("file_offset_absolute", 42956288, 936932, 936932),
                ("content_offset_plus_file_offset", 42958336, 936932, 936932),
                ("file_offset_minus_content_offset", 42954240, 936932, 936932),
            ],
        )

    def test_rejects_offsets_that_cross_the_toc_or_leave_file(self):
        header = {"ContentOffset": 2048, "TocOffset": 4096}
        entry = {"file_offset": 4000, "file_size": 200, "extract_size": 200}
        with self.assertRaises(DatabaseExtractError):
            cpk_entry_offset_candidates(header, entry, 5000)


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
