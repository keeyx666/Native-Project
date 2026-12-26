from __future__ import annotations

import unittest

from tools.pes_model.pes18_dt33_boots_catalog_extract import (
    BootsCatalogError,
    select_boots_entries,
    safe_boot_relative_path,
)


class Dt33BootsCatalogTests(unittest.TestCase):
    def test_selects_only_supported_files_inside_boots_prefix(self):
        rows = [
            {"path": "common/character0/model/character/boots/k2011/boots.model"},
            {"path": "common/character0/model/character/boots/k2011/boots.mtl"},
            {"path": "common/character0/model/character/boots/k2011/k2011_c.dds"},
            {"path": "common/character0/model/character/boots/BootsList.bin"},
            {"path": "common/character0/model/character/face/real/100117/face_high_x360.model"},
            {"path": "common/character0/model/character/boots/k2011/notes.txt"},
        ]
        selected = select_boots_entries(rows)
        self.assertEqual(
            [path for path, _ in selected],
            ["BootsList.bin", "k2011/boots.model", "k2011/boots.mtl", "k2011/k2011_c.dds"],
        )

    def test_rejects_traversal_inside_boots_prefix(self):
        with self.assertRaises(BootsCatalogError):
            safe_boot_relative_path("common/character0/model/character/boots/../outside.model")

    def test_case_insensitive_duplicate_is_rejected(self):
        rows = [
            {"path": "common/character0/model/character/boots/k2011/boots.model"},
            {"path": "common/character0/model/character/boots/K2011/BOOTS.MODEL"},
        ]
        with self.assertRaises(BootsCatalogError):
            select_boots_entries(rows)

    def test_unrelated_and_unsupported_entries_are_not_selected(self):
        self.assertIsNone(safe_boot_relative_path(
            "common/character0/model/character/boots/k2011/readme.txt"
        ))
        self.assertIsNone(safe_boot_relative_path(
            "common/character0/model/character/face/real/100117/face.model"
        ))


if __name__ == "__main__":
    unittest.main()
