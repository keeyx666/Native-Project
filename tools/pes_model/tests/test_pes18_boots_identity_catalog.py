import unittest

from tools.pes_model.pes18_boots_identity_catalog import (
    BootsIdentityCatalogError,
    select_boots_database,
    select_spike_thumbnails,
)


class BootsIdentityCatalogTests(unittest.TestCase):
    def test_selects_one_exact_boots_database_entry(self):
        rows = [
            {"path": "common/etc/pesdb/Boots.bin", "file_size": 256, "extract_size": 256},
            {"path": "common/etc/pesdb/Player.bin", "file_size": 4096, "extract_size": 4096},
        ]
        self.assertEqual(select_boots_database(rows)["path"], "common/etc/pesdb/Boots.bin")

    def test_missing_or_duplicate_boots_database_fails_closed(self):
        with self.assertRaisesRegex(BootsIdentityCatalogError, "found 0"):
            select_boots_database([])
        rows = [
            {"path": "common/etc/pesdb/Boots.bin", "file_size": 256, "extract_size": 256},
            {"path": "common/etc/pesdb/Boots.bin", "file_size": 256, "extract_size": 256},
        ]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "found 2"):
            select_boots_database(rows)

    def test_boots_database_size_cap_is_enforced(self):
        rows = [{"path": "common/etc/pesdb/Boots.bin",
                 "file_size": 17 * 1024 * 1024, "extract_size": 17 * 1024 * 1024}]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "16 MiB"):
            select_boots_database(rows)

    def test_selects_only_direct_spike_thumbnail_dds(self):
        rows = [
            {"path": "common/render/thumbnail/spike/k0051_t.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/render/thumbnail/spike/ek0051_l.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/render/thumbnail/spike/sub/k0052_t.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/character0/model/character/boots/k0051/boots.model",
             "file_size": 1024, "extract_size": 1024},
            {"path": "common/render/thumbnail/spike/readme.txt", "file_size": 64, "extract_size": 64},
        ]
        selected = select_spike_thumbnails(rows)
        self.assertEqual([name for name, _row in selected], ["ek0051_l.dds", "k0051_t.dds"])
        self.assertEqual([int(name[2:6] if name.lower().startswith("ek") else name[1:5])
                          for name, _row in selected], [51, 51])

    def test_rejects_case_insensitive_duplicate_thumbnail_names(self):
        rows = [
            {"path": "common/render/thumbnail/spike/k0051_t.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/render/thumbnail/spike/K0051_T.DDS", "file_size": 512, "extract_size": 512},
        ]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "duplicate"):
            select_spike_thumbnails(rows)

    def test_thumbnail_size_cap_is_enforced(self):
        rows = [{"path": "common/render/thumbnail/spike/k0051_t.dds",
                 "file_size": 3 * 1024 * 1024, "extract_size": 512}]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "2 MiB"):
            select_spike_thumbnails(rows)

    def test_unrelated_or_traversal_paths_are_not_selected(self):
        rows = [
            {"path": "common/render/thumbnail/spike/../k0051_t.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/render/thumbnail/spike/k0051_t.dds/extra", "file_size": 512, "extract_size": 512},
        ]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "no k####_\\*.dds"):
            select_spike_thumbnails(rows)


if __name__ == "__main__":
    unittest.main()
