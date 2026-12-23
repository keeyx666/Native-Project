import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/cpk_audio_candidate_inventory.py")
SPEC = importlib.util.spec_from_file_location("cpk_audio_candidate_inventory", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)

class AudioCandidateInventoryTests(unittest.TestCase):
    def test_classifies_voice_commentary_stadium_and_sound_streams(self):
        cases = {
            "common/sound/commentary/eng/goal.awb": {"commentary", "voice", "effects", "audio_container_or_stream"},
            "common/sound/stadium/crowd_loop.adx": {"stadium", "effects", "audio_container_or_stream"},
            "common/sound/se/whistle_01.hca": {"effects", "audio_container_or_stream"},
            "common/sound/voice/player_callname.bin": {"voice", "effects", "sound_data_container"},
            "common/music/bgm_01.acb": {"music", "audio_container_or_stream"},
        }
        for path, expected in cases.items():
            with self.subTest(path=path):
                self.assertTrue(expected.issubset(set(MODULE.classify(path))))

    def test_ignores_unrelated_geometry_and_texture_assets(self):
        for path in ("common/character/body/body.skl", "common/character/face/face.dds"):
            with self.subTest(path=path):
                self.assertEqual(MODULE.classify(path), [])

if __name__ == "__main__":
    unittest.main()
