import importlib.util
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/cpk_body_candidate_inventory.py")
SPEC = importlib.util.spec_from_file_location("cpk_body_candidate_inventory", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)

class BodyCandidatePatternTests(unittest.TestCase):
    def test_torso_and_full_body_names_are_candidates(self):
        candidates = [
            "common/character1/model/character/body/torso.model",
            "common/character1/model/character/body/upperbody.fmdl",
            "common/character1/model/character/body/lowerbody.model",
            "common/character1/model/character/body/fullbody.model",
            "common/character1/model/character/body/bodymesh.model",
            "common/character1/model/character/body/chest.model",
        ]
        for path in candidates:
            with self.subTest(path=path):
                self.assertRegex(path, MODULE.BODY_RE)
                self.assertRegex(path, MODULE.MODEL_RE)

    def test_unrelated_assets_are_not_body_candidates(self):
        for path in (
            "common/character1/model/character/face/face_high_x360.model",
            "common/character1/model/character/boots/boots.model",
        ):
            with self.subTest(path=path):
                self.assertIsNone(MODULE.BODY_RE.search(path))

if __name__ == "__main__":
    unittest.main()
