import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/content_rar_model_asset_probe.py")
SPEC = importlib.util.spec_from_file_location("content_rar_model_asset_probe", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class ModelAssetPathTests(unittest.TestCase):
    def test_recognizes_face_and_body_animation_skeleton_asset_extensions(self):
        self.assertEqual(
            MODULE.classify_asset_path(
                "common/anime/FoxAnim/Face/CharacterAssets/face_anim_skel.ask"
            ),
            ["skeleton_asset"],
        )
        self.assertEqual(
            MODULE.classify_asset_path(
                "common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig"
            ),
            ["skeleton_container"],
        )
        self.assertEqual(
            MODULE.classify_asset_path(
                "common/anime/FoxAnim/Face/Animations/Add/face_eye.gani"
            ),
            ["animation_clip"],
        )
        self.assertEqual(
            MODULE.classify_asset_path(
                "common/anime/FoxAnim/Body/CharacterAssets/body_skel.frig"
            ),
            ["skeleton_container"],
        )
        self.assertEqual(
            MODULE.classify_asset_path(
                "common/anime/FoxAnim/Body/Animations/body_anime_file0.mtar"
            ),
            ["animation_archive"],
        )

    def test_prioritizes_face_rig_then_face_clips_then_body_rig_and_clips(self):
        paths = [
            "common/character1/model/player.model",
            "common/anime/FoxAnim/Body/Animations/body_anime_file0.mtar",
            "common/anime/FoxAnim/Body/CharacterAssets/body_skel.frig",
            "common/anime/FoxAnim/Face/Animations/Add/face_eye.gani",
            "common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig",
            "common/anime/Mbinfo/bin/Animation.bin",
        ]
        priorities = [MODULE.asset_candidate_priority(path) for path in paths]
        self.assertEqual(
            priorities,
            [110, 4, 3, 1, 0, 2],
        )

    def test_inner_cpk_crc_helper_supports_direct_script_import_context(self):
        import builtins
        import sys
        from unittest.mock import patch
        from tools.pes_model.pes18_x360_database_extract import cri_cpk_file_crc32

        payload = b"direct script import context"
        expected = cri_cpk_file_crc32(payload)
        original_import = builtins.__import__

        def import_without_repo_package(name, *args, **kwargs):
            if name == "tools.pes_model.pes18_x360_database_extract":
                raise ModuleNotFoundError("No module named 'tools'", name="tools")
            return original_import(name, *args, **kwargs)

        sys.modules.pop("pes18_x360_database_extract", None)
        with patch("builtins.__import__", side_effect=import_without_repo_package):
            result = MODULE.verify_inner_cpk_file_crc(payload, expected, True)
        self.assertEqual(result["status"], "matched")

    def test_inner_cpk_crc_is_fail_closed_when_enabled(self):
        from tools.pes_model.pes18_x360_database_extract import cri_cpk_file_crc32
        payload = b"face animation source bytes"
        expected = cri_cpk_file_crc32(payload)
        self.assertEqual(
            MODULE.verify_inner_cpk_file_crc(payload, expected, True)["status"],
            "matched",
        )
        self.assertEqual(
            MODULE.verify_inner_cpk_file_crc(payload, expected ^ 1, True)["status"],
            "mismatch",
        )
        self.assertEqual(
            MODULE.verify_inner_cpk_file_crc(payload, None, True)["status"],
            "missing_toc_crc",
        )
        self.assertEqual(
            MODULE.verify_inner_cpk_file_crc(payload, None, False)["status"],
            "disabled_not_required",
        )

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

    def test_directory_toc_accepts_utf_parser_column_objects(self):
        real_toc = {
            "table_name": "CpkTocInfoEx",
            "columns": [
                {"name": "DirName", "flags": 0x50, "constant": None},
                {"name": "FileName", "flags": 0x50, "constant": None},
                {"name": "FileOffset", "flags": 0x50, "constant": None},
                {"name": "FileSize", "flags": 0x50, "constant": None},
                {"name": "ExtractSize", "flags": 0x50, "constant": None},
            ],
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

    def test_cpk_asset_probe_rejects_metadata_tables_without_real_directory(self):
        import sys
        import types
        from unittest.mock import patch

        header_values = {
            "TocOffset": 100, "TocSize": 32,
            "EtocOffset": 200, "EtocSize": 32,
            "ItocOffset": 300, "ItocSize": 32,
            "GtocOffset": 400, "GtocSize": 32,
        }
        packets = {
            0: {"table_name": "CpkHeader", "columns": ["TocOffset"], "rows": [header_values]},
            100: {"table_name": "CpkEtocInfo", "columns": ["LocalDir", "UpdateDateTime"],
                  "rows": [{"LocalDir": "common/player", "UpdateDateTime": 1}]},
            200: {"table_name": "CpkEtocInfo", "columns": ["LocalDir", "UpdateDateTime"],
                  "rows": [{"LocalDir": "common/player", "UpdateDateTime": 1}]},
            300: {"table_name": "CpkExtendId", "columns": ["", ""], "rows": [{"": 1}]},
            400: {"table_name": "CpkGtocInfo", "columns": ["Glink", "Flink"], "rows": [{"Glink": 1, "Flink": 1}]},
        }
        fake = types.ModuleType("cpk_sparse_utf_inventory")
        fake.PACKETS = (
            ("TocOffset", b"TOC ", "TOC_HDR"),
            ("EtocOffset", b"ETOC", "ETOC_HDR"),
            ("ItocOffset", b"ITOC", "ITOC_HDR"),
            ("GtocOffset", b"GTOC", "GTOC_HDR"),
        )
        fake.read_utf_packet = lambda read_at, offset, tag, size, declared_payload_size=None: (packets[offset], 16)
        with patch.dict(sys.modules, {"cpk_sparse_utf_inventory": fake}):
            with self.assertRaisesRegex(ValueError, "no valid CPK file-directory TOC"):
                MODULE.build_cpk_asset_candidates(lambda offset, length: bytes(length), 1000)

    def test_cpk_asset_probe_accepts_real_filename_directory_and_ignores_etoc(self):
        import sys
        import types
        from unittest.mock import patch

        header_values = {
            "TocOffset": 100, "TocSize": 32,
            "EtocOffset": 200, "EtocSize": 32,
            "ItocOffset": 300, "ItocSize": 32,
            "GtocOffset": 400, "GtocSize": 32,
        }
        packets = {
            0: {"table_name": "CpkHeader", "columns": ["TocOffset"], "rows": [header_values]},
            100: {
                "table_name": "CpkTocInfoEx",
                "columns": [
                    {"name": "DirName", "flags": 0x50, "constant": None},
                    {"name": "FileName", "flags": 0x50, "constant": None},
                    {"name": "FileOffset", "flags": 0x50, "constant": None},
                    {"name": "FileSize", "flags": 0x50, "constant": None},
                    {"name": "ExtractSize", "flags": 0x50, "constant": None},
                    {"name": "ID", "flags": 0x50, "constant": None},
                ],
                "rows": [{
                    "DirName": "common/character1/model",
                    "FileName": "player.model",
                    "FileOffset": 512,
                    "FileSize": 16,
                    "ExtractSize": 16,
                    "ID": 1,
                }],
            },
            200: {"table_name": "CpkEtocInfo", "columns": ["LocalDir"], "rows": [{"LocalDir": "common/player"}]},
            300: {"table_name": "CpkExtendId", "columns": ["", ""], "rows": [{"": 1}]},
            400: {"table_name": "CpkGtocInfo", "columns": ["Glink", "Flink"], "rows": [{"Glink": 1, "Flink": 1}]},
        }
        fake = types.ModuleType("cpk_sparse_utf_inventory")
        fake.PACKETS = (
            ("TocOffset", b"TOC ", "TOC_HDR"),
            ("EtocOffset", b"ETOC", "ETOC_HDR"),
            ("ItocOffset", b"ITOC", "ITOC_HDR"),
            ("GtocOffset", b"GTOC", "GTOC_HDR"),
        )
        fake.read_utf_packet = lambda read_at, offset, tag, size, declared_payload_size=None: (packets[offset], 16)
        with patch.dict(sys.modules, {"cpk_sparse_utf_inventory": fake}):
            _, candidates, diagnostics = MODULE.build_cpk_asset_candidates(
                lambda offset, length: bytes(length), 1000
            )
        self.assertEqual(len(candidates), 1)
        self.assertEqual(candidates[0]["path"], "common/character1/model/player.model")
        self.assertTrue(any(row.get("table_name") == "CpkEtocInfo" for row in diagnostics))

    def test_candidate_payload_decoder_accepts_raw_and_crilayla_entries(self):
        from tools.pes_model.tests.test_crilayla import make_literal_payload

        raw = b"raw player animation candidate"
        decoded_raw, raw_codec = MODULE.extract_candidate_cpk_payload(
            raw,
            stored_size=len(raw),
            extract_size=len(raw),
            max_output_size=1024,
        )
        self.assertEqual(decoded_raw, raw)
        self.assertEqual(raw_codec, "raw")

        body = b"GANI"
        header = bytes(0x100)
        compressed = make_literal_payload(body, header)
        decoded, codec = MODULE.extract_candidate_cpk_payload(
            compressed,
            stored_size=len(compressed),
            extract_size=0x100 + len(body),
            max_output_size=1024,
        )
        self.assertEqual(codec, "crilayla")
        self.assertEqual(decoded, header + body)

    def test_classifies_known_payload_prefixes_without_guessing_unknowns(self):
        self.assertEqual(MODULE.classify_prefix(b"abcWESYS" + bytes(8)), "WESYS")
        self.assertEqual(MODULE.classify_prefix(b"MODEL" + bytes(8)), "MODEL")
        self.assertEqual(MODULE.classify_prefix(b"DDS " + bytes(8)), "DDS")
        self.assertEqual(MODULE.classify_prefix(b"FTEX" + bytes(8)), "FTEX")
        self.assertEqual(MODULE.classify_prefix(b"FMDL" + bytes(8)), "FMDL")
        self.assertEqual(MODULE.classify_prefix(b"random-data"), "unknown")


if __name__ == "__main__":
    unittest.main()
