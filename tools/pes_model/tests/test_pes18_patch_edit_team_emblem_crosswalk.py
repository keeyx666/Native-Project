import unittest

from tools.pes_model.pes18_patch_edit_team_emblem_crosswalk import (
    build_crosswalk,
    build_emblem_path_map,
    extract_kit_team_ids,
)


class Pes18PatchEditTeamEmblemCrosswalkTests(unittest.TestCase):
    def test_emblem_path_map_prefers_full_size_png(self):
        entries = [
            {"path": "common/render/symbol/emblemLc/emb_0001_l.png"},
            {"path": "common/render/symbol/emblemLc/emb_0001.dds"},
            {"path": "common/render/symbol/emblemLc/emb_0001.png"},
            {"path": "common/render/symbol/emblemLc/emb_0005.png"},
        ]
        result = build_emblem_path_map(entries)
        self.assertEqual(
            result[1],
            "common/render/symbol/emblemLc/emb_0001.png",
        )
        self.assertEqual(
            result[5],
            "common/render/symbol/emblemLc/emb_0005.png",
        )

    def test_extracts_distinct_numeric_kit_team_folders(self):
        entries = [
            {"path": "common/character0/model/character/uniform/team/100/100_DEF_1st_realUni.bin"},
            {"path": "common/character0/model/character/uniform/team/100/100_DEF_2nd_realUni.bin"},
            {"path": "common/character0/model/character/uniform/team/101/101_DEF_1st_realUni.bin"},
            {"path": "common/character0/model/character/uniform/team/x/ignore.bin"},
        ]
        self.assertEqual(extract_kit_team_ids(entries), {100, 101})

    def test_selects_big_endian_only_when_exact_matches_dominate(self):
        teams = [
            {
                "team_id_be_candidate": 100,
                "team_name": "Manchester United",
                "team_short_name": "MAN",
                "raw_team_emblem_id_hex": "0001",
                "team_emblem_id_be_candidate": 1,
                "team_emblem_id_le_candidate": 256,
            },
            {
                "team_id_be_candidate": 101,
                "team_name": "Arsenal",
                "team_short_name": "ARS",
                "raw_team_emblem_id_hex": "0005",
                "team_emblem_id_be_candidate": 5,
                "team_emblem_id_le_candidate": 1280,
            },
            {
                "team_id_be_candidate": 102,
                "team_name": "No emblem",
                "team_short_name": "NONE",
                "raw_team_emblem_id_hex": "00ff",
                "team_emblem_id_be_candidate": 0x00FF,
                "team_emblem_id_le_candidate": 0xFF00,
            },
        ]
        report = build_crosswalk(
            teams,
            {
                1: "common/render/symbol/emblemLc/emb_0001.png",
                5: "common/render/symbol/emblemLc/emb_0005.png",
            },
            {100, 101, 102},
        )
        self.assertEqual(report["status"], "mapped")
        self.assertEqual(report["selected_endianness"], "be")
        self.assertEqual(report["mapped_team_emblem_count"], 2)
        mapped = {row["team_id"]: row["emblem_path"] for row in report["team_mappings"]}
        self.assertEqual(mapped[100], "common/render/symbol/emblemLc/emb_0001.png")
        self.assertEqual(mapped[101], "common/render/symbol/emblemLc/emb_0005.png")
        self.assertIsNone(report["team_mappings"][2]["emblem_path"])

    def test_refuses_to_select_endianness_when_both_candidates_match(self):
        teams = [
            {
                "team_id_be_candidate": 100,
                "team_name": "Ambiguous",
                "team_short_name": "AMB",
                "raw_team_emblem_id_hex": "0101",
                "team_emblem_id_be_candidate": 257,
                "team_emblem_id_le_candidate": 257,
            },
        ]
        report = build_crosswalk(teams, {257: "common/render/symbol/emblemLc/emb_0257.png"}, {100})
        self.assertEqual(report["status"], "ambiguous_no_mapping")
        self.assertIsNone(report["selected_endianness"])
        self.assertEqual(report["mapped_team_emblem_count"], 0)
        self.assertEqual(report["endian_candidates"]["be"]["coverage"], 1.0)
        self.assertEqual(report["endian_candidates"]["le"]["coverage"], 1.0)

    def test_keeps_unmatched_numeric_ids_separate(self):
        teams = [
            {
                "team_id_be_candidate": 100,
                "team_name": "No direct image",
                "team_short_name": "N/A",
                "raw_team_emblem_id_hex": "0099",
                "team_emblem_id_be_candidate": 153,
                "team_emblem_id_le_candidate": 39168,
            },
        ]
        report = build_crosswalk(teams, {1: "common/render/symbol/emblemLc/emb_0001.png"}, {100})
        self.assertEqual(report["status"], "ambiguous_no_mapping")
        self.assertIsNone(report["selected_endianness"])
        self.assertEqual(
            report["endian_candidates"]["be"]["non_default_values_not_in_emblema_index"],
            [153],
        )


if __name__ == "__main__":
    unittest.main()
