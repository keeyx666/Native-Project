import csv
import json
import unittest
from pathlib import Path

from tools.pes_model.pes18_face_ask_crosswalk import (
    FaceAskCrosswalkError,
    build_crosswalk,
    read_csv,
)


ROOT = Path(__file__).resolve().parents[3]
DATA = ROOT / "docs" / "phases" / "data"


class FaceAskCrosswalkTests(unittest.TestCase):
    def setUp(self):
        self.frig_path = DATA / "PHASE399_DT13_X36_FACE_FRIG_CHANNEL_MAP.csv"
        self.summary_path = DATA / "PHASE399_DT13_X36_FACE_VALIDATION_SUMMARY.json"
        self.frig_bytes = self.frig_path.read_bytes()
        self.frig_rows = read_csv(self.frig_path)
        self.summary = json.loads(self.summary_path.read_text(encoding="utf-8"))

        face_names = [
            "dsk_neckback", "dsk_scm", "dsk_clavicle_l", "dsk_clavicle_r",
            "sk_chest", "sk_head", "sk_neck",
            "skf_brow_i_l", "skf_brow_i_r", "skf_brow_o_l", "skf_brow_o_r",
            "skf_cheek_l", "skf_cheek_r", "skf_cheek_s_l", "skf_cheek_s_r",
            "skf_doublechin", "skf_eyelid_b_l", "skf_eyelid_b_r",
            "skf_eyelid_t_l", "skf_eyelid_t_r", "skf_glabella", "skf_jaw",
            "skf_lip_b_c", "skf_lip_b_l", "skf_lip_b_r", "skf_lip_s_l",
            "skf_lip_s_r", "skf_lip_t_c", "skf_lip_t_l", "skf_lip_t_r",
            "skf_lip_volume", "skf_nasolabialfold_t_l", "skf_nasolabialfold_t_r",
            "skf_nose", "skf_nosewing_l", "skf_nosewing_r",
            "skf_orbicularisoculi_b_l", "skf_orbicularisoculi_b_r",
        ]
        self.face_audit = {
            "player_id": "100117",
            "face": {
                "source_path": "100117/face_high_x360.model",
                "source_wrapper_sha256": "a" * 64,
                "decoded_model_sha256": "b" * 64,
                "bone_name_count": len(face_names),
                "model_palette_bones_in_file_order": [
                    {"model_palette_index": index, "name": name}
                    for index, name in enumerate(face_names)
                ],
                "active_weight_bones": [
                    name for name in face_names if name.startswith("skf_") or name in {
                        "dsk_neckback", "dsk_scm", "sk_chest", "sk_head", "sk_neck"
                    }
                ],
            },
        }

    def test_exact_name_crosswalk_exposes_unmatched_bones_and_candidate(self):
        result = build_crosswalk(
            self.face_audit, self.frig_rows, self.summary, self.frig_bytes
        )
        counts = result["counts"]
        self.assertEqual(counts["face_model_palette_bones"], 38)
        self.assertEqual(counts["ask_bones"], 31)
        self.assertEqual(counts["frig_units"], 32)
        self.assertEqual(counts["frig_channels"], 59)
        self.assertEqual(counts["exact_name_matches"], 29)
        self.assertEqual(counts["ask_only_no_exact_name"], 2)
        self.assertEqual(counts["face_model_only_no_ask_track"], 2)
        self.assertEqual(counts["body_skeleton_anchors"], 7)

        ask_only = {
            row["ask_bone_name"]: row
            for row in result["mapping"]["ask_only_no_exact_name"]
        }
        self.assertEqual(
            ask_only["skf_head"]["candidate_face_anchor"]["model_palette_name"],
            "sk_head",
        )
        self.assertEqual(ask_only["skf_head"]["mapping_class"], "ask_only_no_exact_face_palette_name")
        self.assertNotEqual(ask_only["skf_head"]["mapping_class"], "exact_name_match")
        self.assertIsNone(ask_only["NMdriverB"]["model_palette_index"])

        face_only = {
            row["model_palette_name"]: row
            for row in result["mapping"]["face_model_only_no_ask_track"]
        }
        self.assertEqual(set(face_only), {"skf_doublechin", "skf_lip_volume"})
        self.assertTrue(all(row["active_weighted_in_face_model"] for row in face_only.values()))

    def test_explicit_frig_channel_indices_are_not_bone_indices(self):
        result = build_crosswalk(
            self.face_audit, self.frig_rows, self.summary, self.frig_bytes
        )
        jaw = next(
            row for row in result["mapping"]["exact_name_matches"]
            if row["ask_bone_name"] == "skf_jaw"
        )
        self.assertEqual(jaw["ask_bone_index"], 1)
        self.assertEqual([row["channel_index"] for row in jaw["frig_channels"]], [4])
        self.assertEqual([row["channel_type"] for row in jaw["frig_channels"]], ["QUAT"])
        self.assertEqual(jaw["frig_channels"][0]["unit_index"], 2)

        root = result["mapping"]["root_motion_channels"]
        self.assertFalse(root["skin_bone"])
        self.assertEqual([row["channel_index"] for row in root["channels"]], [0, 1])
        self.assertFalse(result["gates"]["face_model_bind_transform_to_ask_verified"])

    def test_preserves_model_palette_file_order(self):
        result = build_crosswalk(
            self.face_audit, self.frig_rows, self.summary, self.frig_bytes
        )
        jaw = next(
            row for row in result["mapping"]["exact_name_matches"]
            if row["ask_bone_name"] == "skf_jaw"
        )
        self.assertEqual(
            jaw["model_palette_index"],
            next(
                row["model_palette_index"]
                for row in self.face_audit["face"]["model_palette_bones_in_file_order"]
                if row["name"] == "skf_jaw"
            ),
        )

    def test_phase400_committed_snapshot_has_exact_indices_and_unmatched_rows(self):
        snapshot = DATA / "PHASE400_PLAYER_100117_FACE_DT13_ASK_FRIG_CROSSWALK.csv"
        with snapshot.open("r", encoding="utf-8", newline="") as stream:
            rows = list(csv.DictReader(stream))

        exact = [row for row in rows if row["mapping_class"] == "exact_name_match"]
        ask_only = [row for row in rows if row["mapping_class"] == "ask_only_no_exact_face_palette_name"]
        face_only = [row for row in rows if row["mapping_class"] == "face_model_only_no_ask_track"]
        anchors = [row for row in rows if row["mapping_class"] == "body_skeleton_anchor"]
        root = [row for row in rows if row["mapping_class"] == "root_motion_not_skin_bone"]

        self.assertEqual(len(rows), 41)
        self.assertEqual(len(exact), 29)
        self.assertEqual(len(ask_only), 2)
        self.assertEqual(len(face_only), 2)
        self.assertEqual(len(anchors), 7)
        self.assertEqual(len(root), 1)

        by_ask = {row["ask_bone_name"]: row for row in exact}
        self.assertEqual(by_ask["skf_jaw"]["ask_bone_index"], "1")
        self.assertEqual(by_ask["skf_jaw"]["model_palette_index"], "7")
        self.assertEqual(by_ask["skf_lip_b_l"]["model_palette_index"], "34")
        self.assertEqual(by_ask["skf_lip_b_c"]["model_palette_index"], "37")
        self.assertEqual(by_ask["skf_eyelid_t_r"]["channel_indices"], "29")
        self.assertEqual(by_ask["skf_lip_s_r"]["channel_indices"], "55;56")

        self.assertEqual(
            {row["ask_bone_name"] for row in ask_only},
            {"skf_head", "NMdriverB"},
        )
        self.assertEqual(
            {row["model_palette_name"] for row in face_only},
            {"skf_lip_volume", "skf_doublechin"},
        )
        self.assertEqual(root[0]["channel_indices"], "0;1")
        self.assertEqual(root[0]["mapping_class"], "root_motion_not_skin_bone")

    def test_rejects_incomplete_frig_channel_coverage(self):
        with self.assertRaises(FaceAskCrosswalkError):
            build_crosswalk(
                self.face_audit, self.frig_rows[:-1], self.summary, self.frig_bytes
            )

    def test_rejects_missing_palette_order_evidence(self):
        incomplete = {"player_id": "100117", "face": {"active_weight_bones": []}}
        with self.assertRaises(FaceAskCrosswalkError):
            build_crosswalk(incomplete, self.frig_rows, self.summary, self.frig_bytes)

    def test_rejects_frig_unit_reassignment_and_wrong_channel_type_id(self):
        bad_unit = [dict(row) for row in self.frig_rows]
        jaw = next(row for row in bad_unit if row["ask_bone_name"] == "skf_jaw")
        jaw["frig_unit_index"] = "1"
        with self.assertRaises(FaceAskCrosswalkError):
            build_crosswalk(self.face_audit, bad_unit, self.summary, self.frig_bytes)
        bad_type = [dict(row) for row in self.frig_rows]
        bad_type[4]["observed_channel_type_id"] = "3"
        with self.assertRaises(FaceAskCrosswalkError):
            build_crosswalk(self.face_audit, bad_type, self.summary, self.frig_bytes)

    def test_rejects_wrong_player_identity_and_unpinned_dt13_source(self):
        wrong_player = dict(self.face_audit)
        wrong_player["player_id"] = "100118"
        with self.assertRaisesRegex(FaceAskCrosswalkError, "pinned to player 100117"):
            build_crosswalk(wrong_player, self.frig_rows, self.summary, self.frig_bytes)
        wrong_summary = json.loads(json.dumps(self.summary))
        wrong_summary["source_archive"]["sha256"] = "0" * 64
        with self.assertRaisesRegex(FaceAskCrosswalkError, "pinned 31/32/59"):
            build_crosswalk(self.face_audit, self.frig_rows, wrong_summary, self.frig_bytes)

    def test_rejects_active_weight_outside_model_palette(self):
        bad = json.loads(json.dumps(self.face_audit))
        bad["face"]["active_weight_bones"].append("invented_weight_bone")
        with self.assertRaisesRegex(FaceAskCrosswalkError, "not a subset"):
            build_crosswalk(bad, self.frig_rows, self.summary, self.frig_bytes)

    def test_rejects_duplicate_frig_channel_and_ask_parent_cycle(self):
        duplicate_channel = [dict(row) for row in self.frig_rows]
        duplicate_channel[-1]["channel_index"] = duplicate_channel[-2]["channel_index"]
        with self.assertRaisesRegex(FaceAskCrosswalkError, "channel indices"):
            build_crosswalk(self.face_audit, duplicate_channel, self.summary, self.frig_bytes)

        cyclic = [dict(row) for row in self.frig_rows]
        for row in cyclic:
            if row["ask_bone_index"] == "1":
                row["ask_parent_index"] = "2"
                row["ask_parent_name"] = "skf_brow_o_l"
            elif row["ask_bone_index"] == "2":
                row["ask_parent_index"] = "1"
                row["ask_parent_name"] = "skf_jaw"
        with self.assertRaisesRegex(FaceAskCrosswalkError, "parent cycle"):
            build_crosswalk(self.face_audit, cyclic, self.summary, self.frig_bytes)


if __name__ == "__main__":
    unittest.main()
