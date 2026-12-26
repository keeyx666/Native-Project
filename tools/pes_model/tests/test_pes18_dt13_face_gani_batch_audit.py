import unittest
from tools.pes_model.pes18_dt13_face_gani_batch_audit import (
    GaniBatchAuditError, safe_gani_relative_path, validate_parsed_clip,
)


def fixture_parsed(frig_types, frig_units):
    channels = []
    for unit_index, channel_ids in sorted(frig_units.items()):
        for index in sorted(channel_ids):
            kind = frig_types[index]
            key = {"frame": 0}
            if kind in (0, 5):
                key.update({"packed_fractions": [0.0, 0.0, 1.0],
                            "quaternion_candidate_xyzw": [0.0, 0.0, 0.0, 1.0]})
                value_size = 12
            else:
                component_count = {1: 1, 2: 2, 3: 3, 4: 4, 6: 3}[kind]
                key.update({
                    "value": [0.0] * component_count,
                    "component_status": ["finite"] * component_count,
                    "component_raw_hex": ["0000"] * component_count,
                    "component_raw_bits_hex": ["0x0000"] * component_count,
                    "component_data_offsets": [i * 2 for i in range(component_count)],
                })
                value_size = 16
            channels.append({
                "group_index": unit_index, "channel_index": index, "type": kind,
                "value_size": value_size, "key_count": 1, "last_key_frame": 0,
                "data_start": 0, "data_end": 128,
                "terminal_form": "static_single_key", "keys": [key],
            })
    channels.sort(key=lambda row: row["channel_index"])
    groups = [
        {"group_index": index, "segment_count": len(frig_units[index])}
        for index in range(32)
    ]
    return {
        "motion": {"track_group_count": 32, "channel_count": 59, "frame_count": 2,
                   "ticks_per_frame": 10, "fps_candidate": 30.0},
        "groups": groups, "channels": channels,
    }


class FaceGaniBatchAuditTests(unittest.TestCase):
    def setUp(self):
        self.frig_types = {i: (0 if i < 31 else 3) for i in range(59)}
        self.frig_types[57], self.frig_types[58] = 5, 6
        self.frig_units = {0: {0, 1}, 1: {2, 3}, 2: {4}}
        next_channel = 5
        for unit in range(3, 32):
            count = 2 if unit < 28 else 1
            self.frig_units[unit] = set(range(next_channel, next_channel + count))
            next_channel += count
        self.assertEqual(next_channel, 59)

    def summary_row(self):
        return {
            "path": "Animations/Base/example.gani", "unit_count": "32",
            "channel_count": "59", "frame_count": "2", "frame_rate_byte_le": "10",
            "channel_type_counts": '{"0":31,"3":26,"5":1,"6":1}',
            "key_timebase_ticks_per_frame_candidate": "96", "decoded_key_count": "59",
            "animated_channels": "0", "static_channels": "59",
            "terminal_zero_channels": "0", "payload_boundary_channels": "0",
            "max_key_tick": "0", "clip_end_tick": "192",
            "max_terminal_bracket_overshoot_ticks": "0",
        }

    def test_safe_path_accepts_only_base_or_add_face_animations(self):
        self.assertEqual(safe_gani_relative_path("Animations/Base/clip.gani"), "Animations/Base/clip.gani")
        self.assertEqual(safe_gani_relative_path("Animations/Add/clip.gani"), "Animations/Add/clip.gani")
        for value in ("../Animations/Base/a.gani", "/Animations/Base/a.gani",
                      "Animations/Hand/a.gani", "Animations/Base/../a.gani",
                      "Animations/Base/a.ask"):
            with self.subTest(value=value):
                with self.assertRaises(GaniBatchAuditError):
                    safe_gani_relative_path(value)

    def test_validates_groups_channels_and_frig_channel_type_ids(self):
        result = validate_parsed_clip(
            fixture_parsed(self.frig_types, self.frig_units),
            self.summary_row(), self.frig_types, self.frig_units,
        )
        self.assertEqual(result["channel_count"], 59)
        self.assertEqual(result["track_group_count"], 32)
        self.assertTrue(all(result["phase399_summary_consistency"].values()))

    def test_rejects_frig_channel_type_mismatch(self):
        parsed = fixture_parsed(self.frig_types, self.frig_units)
        parsed["channels"][0]["type"] = 3
        row = self.summary_row()
        row["channel_type_counts"] = '{"0":30,"3":27,"5":1,"6":1}'
        with self.assertRaisesRegex(GaniBatchAuditError, "does not match FRIG"):
            validate_parsed_clip(parsed, row, self.frig_types, self.frig_units)

    def test_rejects_gani_group_channel_set_that_differs_from_frig(self):
        parsed = fixture_parsed(self.frig_types, self.frig_units)
        parsed["channels"][4]["group_index"] = 1
        with self.assertRaisesRegex(GaniBatchAuditError, "does not match FRIG"):
            validate_parsed_clip(parsed, self.summary_row(), self.frig_types, self.frig_units)

    def test_preserves_null_only_with_exact_fd36_raw_evidence(self):
        parsed = fixture_parsed(self.frig_types, self.frig_units)
        vector = next(row for row in parsed["channels"] if row["type"] == 3)
        key = vector["keys"][0]
        key["value"][0] = None
        key["component_status"][0] = "non_finite_preserved"
        key["component_raw_hex"][0] = "36fd"
        key["component_raw_bits_hex"][0] = "0xFD36"
        result = validate_parsed_clip(parsed, self.summary_row(), self.frig_types, self.frig_units)
        self.assertEqual(result["preserved_non_finite_component_count"], 1)

    def test_rejects_null_without_raw_marker_evidence(self):
        parsed = fixture_parsed(self.frig_types, self.frig_units)
        vector = next(row for row in parsed["channels"] if row["type"] == 3)
        vector["keys"][0]["value"][0] = None
        with self.assertRaisesRegex(GaniBatchAuditError, "non-finite without an accepted raw marker"):
            validate_parsed_clip(parsed, self.summary_row(), self.frig_types, self.frig_units)

    def test_preserves_other_half_nan_only_with_its_own_raw_evidence(self):
        parsed = fixture_parsed(self.frig_types, self.frig_units)
        vector = next(row for row in parsed["channels"] if row["type"] == 3)
        key = vector["keys"][0]
        key["value"][0] = None
        key["component_status"][0] = "non_finite_preserved"
        key["component_raw_hex"][0] = "007e"
        key["component_raw_bits_hex"][0] = "0x7E00"
        result = validate_parsed_clip(parsed, self.summary_row(), self.frig_types, self.frig_units)
        self.assertEqual(result["preserved_non_finite_raw_marker_counts"], {"0x7E00": 1})

    def test_rejects_marker_when_raw_bytes_do_not_support_declared_bits(self):
        parsed = fixture_parsed(self.frig_types, self.frig_units)
        vector = next(row for row in parsed["channels"] if row["type"] == 3)
        key = vector["keys"][0]
        key["value"][0] = None
        key["component_status"][0] = "non_finite_preserved"
        key["component_raw_hex"][0] = "36fd"
        key["component_raw_bits_hex"][0] = "0x7E00"
        with self.assertRaisesRegex(GaniBatchAuditError, "raw provenance disagrees"):
            validate_parsed_clip(parsed, self.summary_row(), self.frig_types, self.frig_units)

    def test_rejects_missing_component_provenance(self):
        parsed = fixture_parsed(self.frig_types, self.frig_units)
        vector = next(row for row in parsed["channels"] if row["type"] == 3)
        del vector["keys"][0]["component_raw_hex"]
        with self.assertRaisesRegex(GaniBatchAuditError, "lacks complete component provenance"):
            validate_parsed_clip(parsed, self.summary_row(), self.frig_types, self.frig_units)

    def test_rejects_missing_channel_index(self):
        parsed = fixture_parsed(self.frig_types, self.frig_units)
        parsed["channels"].pop()
        with self.assertRaisesRegex(GaniBatchAuditError, "decoded channel list"):
            validate_parsed_clip(parsed, self.summary_row(), self.frig_types, self.frig_units)


if __name__ == "__main__":
    unittest.main()
