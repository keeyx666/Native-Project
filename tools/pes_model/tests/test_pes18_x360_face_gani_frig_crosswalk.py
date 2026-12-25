import csv
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_x360_face_gani_frig_crosswalk import (
    FaceGaniCrosswalkError, read_frig_map, build_clip_report,
)

ROOT = Path(__file__).resolve().parents[3]
FRIG = ROOT / "docs/phases/data/PHASE399_DT13_X36_FACE_FRIG_CHANNEL_MAP.csv"

class FaceGaniCrosswalkTests(unittest.TestCase):
    def test_frig_map_covers_exact_channel_range_and_root_is_not_bone(self):
        rig = read_frig_map(FRIG)
        self.assertEqual(set(rig), set(range(59)))
        self.assertEqual(rig[0]["ask_bone_name"], "RIG_ROOT")
        self.assertIsNone(rig[0]["ask_bone_index"])
        self.assertEqual(rig[5]["ask_bone_name"], "skf_brow_o_l")
        self.assertEqual(rig[5]["frig_unit_index"], 3)

    def test_rejects_channel_index_used_as_wrong_frig_unit(self):
        rig = read_frig_map(FRIG)
        rig[5] = dict(rig[5])
        rig[5]["frig_unit_index"] = 5
        fake = {
            "index": 5, "group": 3, "track_hash": 1, "unit_flags": 0,
            "type": 0, "component_bits": 12, "static": False,
            "key_count": 1, "max_tick": 0, "terminal": "zero_step",
            "first_raw_value": {}, "last_raw_value": {},
        }
        with self.assertRaises(FaceGaniCrosswalkError):
            # This structural mismatch is caught before writing any report.
            from tools.pes_model.pes18_x360_face_gani_frig_crosswalk import validate_channel_join
            validate_channel_join(fake, rig[5], {3: {"segment_count": 1}})

if __name__ == "__main__":
    unittest.main()
