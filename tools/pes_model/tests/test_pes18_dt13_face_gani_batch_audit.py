import unittest
from tools.pes_model.pes18_dt13_face_gani_batch_audit import (
    GaniBatchAuditError, safe_gani_relative_path, validate_parsed_clip,
)

def fixture_parsed(frig_types):
    channels = []
    for index, kind in sorted(frig_types.items()):
        key = {"frame": 0}
        if kind in (0, 5):
            key.update({"packed_fractions": [0.0, 0.0, 1.0],
                        "quaternion_candidate_xyzw": [0.0, 0.0, 0.0, 1.0]})
        else:
            key["value"] = [0.0] * (3 if kind in (3, 6) else 1)
        channels.append({"channel_index": index, "type": kind, "key_count": 1,
                         "last_key_frame": 0, "keys": [key]})
    return {"motion": {"track_group_count": 32, "channel_count": 59, "frame_count": 2,
                       "ticks_per_frame": 10, "fps_candidate": 30.0},
            "channels": channels}

class FaceGaniBatchAuditTests(unittest.TestCase):
    def setUp(self):
        self.frig_types = {i: (0 if i < 31 else 3) for i in range(59)}
        self.frig_types[57], self.frig_types[58] = 5, 6

    def test_safe_path_accepts_only_base_or_add_face_animations(self):
        self.assertEqual(safe_gani_relative_path("Animations/Base/clip.gani"), "Animations/Base/clip.gani")
        self.assertEqual(safe_gani_relative_path("Animations/Add/clip.gani"), "Animations/Add/clip.gani")
        for value in ("../Animations/Base/a.gani", "/Animations/Base/a.gani",
                      "Animations/Hand/a.gani", "Animations/Base/../a.gani", "Animations/Base/a.ask"):
            with self.subTest(value=value):
                with self.assertRaises(GaniBatchAuditError):
                    safe_gani_relative_path(value)

    def test_validates_groups_channels_and_frig_channel_type_ids(self):
        row = {"path":"Animations/Base/example.gani", "unit_count":"32", "channel_count":"59",
               "frame_count":"2", "frame_rate_byte_le":"10",
               "channel_type_counts":'{"0":31,"3":26,"5":1,"6":1}',
               "key_timebase_ticks_per_frame_candidate":"96", "decoded_key_count":"59",
               "animated_channels":"0", "static_channels":"59", "max_key_tick":"0",
               "clip_end_tick":"192", "max_terminal_bracket_overshoot_ticks":"0"}
        result = validate_parsed_clip(fixture_parsed(self.frig_types), row, self.frig_types)
        self.assertEqual(result["channel_count"], 59)
        self.assertEqual(result["track_group_count"], 32)
        self.assertTrue(all(result["phase399_summary_consistency"].values()))

    def test_rejects_frig_channel_type_mismatch(self):
        row = {"path":"Animations/Base/example.gani", "unit_count":"32", "channel_count":"59",
               "frame_count":"2", "frame_rate_byte_le":"10",
               "channel_type_counts":'{"0":31,"3":26,"5":1,"6":1}'}
        parsed = fixture_parsed(self.frig_types)
        parsed["channels"][0]["type"] = 3
        row["channel_type_counts"] = '{"0":30,"3":27,"5":1,"6":1}'
        with self.assertRaisesRegex(GaniBatchAuditError, "does not match FRIG"):
            validate_parsed_clip(parsed, row, self.frig_types)

    def test_rejects_missing_channel_index(self):
        row = {"path":"Animations/Base/example.gani", "unit_count":"32", "channel_count":"59",
               "frame_count":"2", "frame_rate_byte_le":"10",
               "channel_type_counts":'{"0":31,"3":26,"5":1,"6":1}'}
        parsed = fixture_parsed(self.frig_types)
        parsed["channels"].pop()
        with self.assertRaisesRegex(GaniBatchAuditError, "decoded channel list"):
            validate_parsed_clip(parsed, row, self.frig_types)

if __name__ == "__main__":
    unittest.main()
