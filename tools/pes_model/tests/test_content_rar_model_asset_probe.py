import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/content_rar_model_asset_probe.py")
SPEC = importlib.util.spec_from_file_location("content_rar_model_asset_probe", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class ModelAssetPathTests(unittest.TestCase):
    def test_recognizes_model_skeleton_material_texture_and_animation_assets(self):
        self.assertEqual(MODULE.classify_asset_path("common/character1/model/player_1.model"), ["mesh_model"])
        self.assertEqual(MODULE.classify_asset_path("common/character1/model/body/body.skl"), ["skeleton"])
        self.assertEqual(MODULE.classify_asset_path("common/character1/model/body/body.mtl"), ["material"])
        self.assertEqual(MODULE.classify_asset_path("common/character1/model/body/skin.dds"), ["texture_dds"])
        self.assertEqual(MODULE.classify_asset_path("common/character1/model/body/skin.ftex"), ["texture_ftex"])
        self.assertEqual(MODULE.classify_asset_path("common/character1/motion/run.mot"), ["animation"])


    def test_recognizes_model_companions_and_character_sidecars(self):
        self.assertEqual(MODULE.classify_asset_path("common/character0/model/body/body.geom"),
                         ["geometry_companion"])
        self.assertEqual(MODULE.classify_asset_path("common/character0/motion/player.hkx"),
                         ["animation_or_physics"])
        self.assertEqual(MODULE.classify_asset_path("common/character0/model/body/body.xml"),
                         ["model_metadata"])
        self.assertEqual(MODULE.classify_asset_path("common/character0/model/body/body.irv"),
                         ["character_auxiliary"])

    def test_binary_candidates_require_character_or_animation_context(self):
        self.assertEqual(MODULE.classify_asset_path("common/character1/model/facebonepoint.bin"),
                         ["binary_character_candidate"])
        self.assertEqual(MODULE.classify_asset_path("common/ui/menu/config.bin"), [])

    def test_rejects_path_traversal_and_windows_separators(self):
        with self.assertRaisesRegex(ValueError, "unsafe"):
            MODULE.safe_asset_path("../escape.model")
        with self.assertRaisesRegex(ValueError, "unsafe"):
            MODULE.safe_asset_path(r"common\\escape.model")

    def test_directory_toc_requires_file_path_and_size_columns(self):
        real_toc = {
            "table_name": "CpkTocInfoEx",
            "columns": ["DirName", "FileName", "FileOffset", "FileSize", "ExtractSize"],
            "rows": [{
                "DirName": "common/player",
                "FileName": "Player.bin",
                "FileOffset": 1024,
                "FileSize": 128,
                "ExtractSize": 128,
            }],
        }
        self.assertTrue(MODULE.is_cpk_directory_table(real_toc))

    def test_etoc_itoc_gtoc_metadata_are_not_filename_directories(self):
        metadata_tables = [
            {"table_name": "CpkEtocInfo", "columns": ["UpdateDateTime", "LocalDir"],
             "rows": [{"UpdateDateTime": 1, "LocalDir": "common/player"}]},
            {"table_name": "CpkExtendId", "columns": ["", ""], "rows": [{"": 1}]},
            {"table_name": "CpkGtocInfo", "columns": ["Glink", "Flink", "Attr"],
             "rows": [{"Glink": 1, "Flink": 1, "Attr": 1}]},
        ]
        for table in metadata_tables:
            with self.subTest(table=table["table_name"]):
                self.assertFalse(MODULE.is_cpk_directory_table(table))

    def test_directory_toc_rejects_partial_file_schema_and_empty_rows(self):
        partial = {
            "table_name": "CpkTocInfo",
            "columns": ["FileName", "FileOffset", "FileSize"],
            "rows": [{"FileName": "Player.bin", "FileOffset": 0, "FileSize": 12}],
        }
        empty = {
            "table_name": "CpkTocInfo",
            "columns": ["FileName", "FileOffset", "FileSize", "ExtractSize"],
            "rows": [],
        }
        self.assertFalse(MODULE.is_cpk_directory_table(partial))
        self.assertFalse(MODULE.is_cpk_directory_table(empty))

    def test_classifies_known_payload_prefixes_without_guessing_unknowns(self):
        self.assertEqual(MODULE.classify_prefix(b"abcWESYS" + bytes(8)), "WESYS")
        self.assertEqual(MODULE.classify_prefix(b"MODEL" + bytes(8)), "MODEL")
        self.assertEqual(MODULE.classify_prefix(b"DDS " + bytes(8)), "DDS")
        self.assertEqual(MODULE.classify_prefix(b"FTEX" + bytes(8)), "FTEX")
        self.assertEqual(MODULE.classify_prefix(b"FMDL" + bytes(8)), "FMDL")
        self.assertEqual(MODULE.classify_prefix(b"random-data"), "unknown")


if __name__ == "__main__":
    unittest.main()
