"""Regression checks for the pinned PES18 X360 dt13 face-audit snapshot.

These tests validate committed evidence tables and provenance metadata. They do
not substitute for decoding the original binary CPK or approving production skinning.
"""

import csv
import json
import re
import unittest
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
DATA = ROOT / "docs" / "phases" / "data"
SOURCE_SHA256 = "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766"


def read_csv(name):
    with (DATA / name).open("r", encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream))


def read_json(name):
    return json.loads((DATA / name).read_text(encoding="utf-8"))


class Dt13FaceAuditEvidenceTests(unittest.TestCase):
    def test_complete_cpk_inventory_is_pinned_and_bounded(self):
        rows = read_csv("PHASE399_DT13_X36_CPK_INVENTORY.csv")
        summary = read_json("PHASE399_DT13_X36_FACE_VALIDATION_SUMMARY.json")
        self.assertEqual(len(rows), 376)
        self.assertEqual(len({row["path"] for row in rows}), 376)
        self.assertTrue(all(row["bounds_ok"] == "True" for row in rows))
        self.assertTrue(all(row["size_match"] == "True" for row in rows))
        self.assertEqual(Counter(row["extension"] for row in rows), {
            ".gani": 306, ".bin": 42, ".mtar": 11,
            ".ask": 9, ".frig": 4, ".geom": 4,
        })
        source = summary["source_archive"]
        self.assertEqual(source["sha256"], SOURCE_SHA256)
        self.assertEqual(source["size_bytes"], 25_397_832)
        self.assertEqual(source["header_ascii"], "CPK ")
        self.assertEqual(source["toc_entry_count"], 376)
        self.assertEqual(summary["inventory_validation"]["payload_bounds_ok_count"], 376)
        self.assertEqual(summary["inventory_validation"]["stored_equals_extract_size_count"], 376)

    def test_face_base_and_add_clips_are_separate_from_hand_assets(self):
        clips = read_csv("PHASE399_DT13_X36_FACE_GANI_SUMMARY.csv")
        inventory = read_csv("PHASE399_DT13_X36_CPK_INVENTORY.csv")
        self.assertEqual(len(clips), 181)
        self.assertEqual(sum(row["path"].startswith("Animations/Base/") for row in clips), 166)
        self.assertEqual(sum(row["path"].startswith("Animations/Add/") for row in clips), 15)
        self.assertTrue(all(row["path"].startswith("Animations/") for row in clips))
        self.assertTrue(all(re.fullmatch(r"[0-9a-f]{64}", row["sha256"]) for row in clips))
        self.assertTrue(all(int(row["unit_count"]) == 32 for row in clips))
        self.assertTrue(all(int(row["channel_count"]) == 59 for row in clips))
        self.assertEqual(sum(row["extension"] == ".gani" and row["path"].startswith("common/anime/FoxAnim/Hand/") for row in inventory), 125)
        self.assertFalse(any(row["path"].startswith("common/anime/FoxAnim/Face/") and row["extension"] == ".mtar" for row in inventory))
        self.assertFalse(any(row["path"].startswith("common/anime/FoxAnim/Face/") and row["extension"] in {".model", ".fmdl"} for row in inventory))

    def test_ask_frig_map_uses_explicit_rig_pairs_not_channel_as_bone_index(self):
        summary = read_json("PHASE399_DT13_X36_FACE_VALIDATION_SUMMARY.json")
        rows = read_csv("PHASE399_DT13_X36_FACE_FRIG_CHANNEL_MAP.csv")
        rig = summary["face_rig"]
        self.assertEqual(rig["ask_bone_count"], 31)
        self.assertEqual(rig["frig_unit_count"], 32)
        self.assertEqual(rig["frig_channel_count"], 59)
        self.assertEqual(len(rows), 59)
        self.assertEqual({int(row["channel_index"]) for row in rows}, set(range(59)))
        self.assertEqual(sum(row["ask_bone_name"] == "RIG_ROOT" for row in rows), 2)
        self.assertEqual(len({row["ask_bone_name"] for row in rows if row["ask_bone_name"] != "RIG_ROOT"}), 31)
        self.assertFalse(rig["channel_index_used_as_bone_index"])
        self.assertEqual(rig["frig_parent_mismatches"], 0)
        self.assertEqual(rig["hierarchy_cycles"], 0)
        expected_types = {0: "QUAT", 3: "VECTOR3", 5: "QUAT_DIFF", 6: "VECTOR_DIFF"}
        for row in rows:
            self.assertEqual(row["observed_channel_type"], expected_types[int(row["observed_channel_type_id"])])
        mapped_bones = {row["ask_bone_name"] for row in rows if row["ask_bone_name"] != "RIG_ROOT"}
        self.assertEqual(len(mapped_bones), 31)

    def test_decoded_key_counts_terminal_classes_and_timing_candidate(self):
        clips = read_csv("PHASE399_DT13_X36_FACE_GANI_SUMMARY.csv")
        summary = read_json("PHASE399_DT13_X36_FACE_VALIDATION_SUMMARY.json")
        decode = summary["clip_decode"]
        self.assertEqual(sum(int(row["decoded_key_count"]) for row in clips), 204_080)
        self.assertEqual(sum(int(row["channel_count"]) for row in clips), 10_679)
        self.assertEqual(decode["channel_count"], 10_679)
        self.assertEqual(decode["decoded_key_count"], 204_080)
        self.assertEqual(decode["terminal_classifications"], {
            "static_single_key": 1766,
            "payload_boundary": 5888,
            "zero_delta_terminal": 3025,
        })
        self.assertEqual(sum(decode["terminal_classifications"].values()), 10_679)
        self.assertEqual(decode["channels_with_terminal_bracket_after_candidate_clip_end"], 167)
        self.assertEqual(decode["max_terminal_bracket_overshoot_ticks"], 203)
        self.assertEqual(decode["nonfinite_key_components"], 0)
        self.assertEqual(decode["nonmonotonic_channel_times"], 0)
        self.assertEqual(summary["face_clips"]["key_timebase_ticks_per_frame_candidate"], 96)
        self.assertTrue(summary["face_rig"]["all_gani_units_match_frig_channel_id_sets"])
        self.assertTrue(summary["face_rig"]["all_frig_channels_0_to_58_covered"])

    def test_cpu_pose_probe_remains_diagnostic_and_production_blocked(self):
        summary = read_json("PHASE399_DT13_X36_FACE_VALIDATION_SUMMARY.json")
        probe = summary["cpu_pose_probe"]
        self.assertTrue(probe["skeleton_fk_pose_probe_ran"])
        self.assertTrue(probe["synthetic_probe_vertices_only"])
        self.assertFalse(probe["actual_face_mesh_skinning_validated"])
        self.assertFalse(summary["production_skinning_validated"])
        self.assertFalse(summary["production_asset_approved"])


if __name__ == "__main__":
    unittest.main()
