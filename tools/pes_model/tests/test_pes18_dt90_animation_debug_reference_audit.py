import unittest
from pathlib import PurePosixPath

from tools.pes_model.pes18_dt90_animation_debug_reference_audit import (
    AnimeDebugAuditError,
    _text_evidence,
    _lua_registry_controls,
    _movement_test_records,
    is_anime_debug_reference,
    safe_path,
)


class Dt90AnimeDebugReferenceAuditTests(unittest.TestCase):
    def test_selects_only_named_anime_debug_and_user_test_paths(self):
        selected = [
            "test/debugData/anime/animeAutoMove.json",
            "test/scripts/debug/Anime/menuDataAddBoneRot.lua",
            "test/scripts/debug/Anime/OutofPlay/menuDataEmotionList.lua",
            "test/flow/UserTest/usr00003631/usr00003631AnimeTest.json",
            "test/scripts/debug/Match/menuDataAnime.lua",
        ]
        for path in selected:
            with self.subTest(path=path):
                self.assertTrue(is_anime_debug_reference(safe_path(path)))

    def test_does_not_select_unrelated_runtime_files_by_name_substring(self):
        ignored = [
            "common/model/character/face/face.model",
            "test/scripts/debug/Match/menuDataPlayer.lua",
            "test/scripts/debug/Sound/menuSoundDebug.lua",
            "test/debugData/physics/player.json",
        ]
        for path in ignored:
            with self.subTest(path=path):
                self.assertFalse(is_anime_debug_reference(safe_path(path)))

    def test_rejects_absolute_drive_and_traversal_paths(self):
        for path in ("/outside/file.lua", "C:/outside/file.lua", "test/../outside.lua"):
            with self.subTest(path=path):
                with self.assertRaises(AnimeDebugAuditError):
                    safe_path(path)

    def test_extracts_debug_bone_rotation_controls_and_limits(self):
        text = """
        registry = {"ANIME", "DEBUG", member="animeBoneHipRotX", add=0.5, max=45.0, min=-45.0, loop=true},
        registry = {"ANIME", "DEBUG", member="animeBoneLHandRotZ", add=0.5, max=90.0, min=-90.0, loop=true},
        registry = {"ANIME", "DEBUG", member="animeBoneJsonReload", max=#strTbleONOFF-1},
        """
        controls = _lua_registry_controls(text)
        self.assertEqual(len(controls), 3)
        self.assertEqual(controls[0]["member"], "animeBoneHipRotX")
        self.assertEqual(controls[0]["add"], 0.5)
        self.assertEqual((controls[0]["min"], controls[0]["max"]), (-45, 45))
        self.assertTrue(controls[0]["loop"])
        self.assertEqual((controls[1]["min"], controls[1]["max"]), (-90, 90))
        self.assertEqual(controls[2]["member"], "animeBoneJsonReload")
        self.assertNotIn("min", controls[2])

    def test_extracts_frame_angle_movement_debug_records(self):
        text = """
        { "frame" : 0, "angle" : 45, "targetX" : 1, "targetY" : 2, "targetZ" : 3, "speedType" : 1, "moveType" : 0, "moveMode" : 2 },
        { "frame" : 120, "angle" : 90, "targetX" : 0, "targetY" : 0, "targetZ" : 0, "speedType" : 2, "moveType" : 1, "moveMode" : 5 },
        """
        rows = _movement_test_records(text)
        self.assertEqual(len(rows), 2)
        self.assertEqual(rows[0]["frame"], 0)
        self.assertEqual(rows[0]["angle"], 45)
        self.assertEqual(rows[0]["targetZ"], 3)
        self.assertEqual(rows[1]["speedType"], 2)
        self.assertEqual(rows[1]["moveMode"], 5)

    def test_json_debug_data_is_parsed_as_json_not_animation_clip(self):
        evidence = _text_evidence(
            b'{"mode":"AnimeTest","animeId":17,"frames":[1,2,3]}',
            "test/flow/UserTest/anime.json",
        )
        self.assertEqual(evidence["json_parse_status"], "valid")
        self.assertEqual(evidence["json_root_type"], "dict")
        self.assertGreater(evidence["keyword_line_hit_count_capped"], 0)

    def test_lua_debug_lines_are_reported_without_execution(self):
        evidence = _text_evidence(
            b'local menu = "AnimeCheck"\nAddBoneRot(1, 2, 3)\n',
            "test/scripts/debug/Anime/menuDataAddBoneRot.lua",
        )
        self.assertEqual(evidence["line_count"], 2)
        self.assertGreater(evidence["keyword_line_hit_count_capped"], 0)
        self.assertNotIn("executed", evidence)


if __name__ == "__main__":
    unittest.main()
