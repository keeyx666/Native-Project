import unittest

from tools.pes_model.pes18_mini_patch_team_flag_pack import (
    TeamFlagPackError,
    output_pack_path,
    parse_flag_path,
)


class Pes18MiniPatchTeamFlagPackTests(unittest.TestCase):
    def test_parses_full_and_low_f_r_team_flag_variants(self):
        self.assertEqual(
            parse_flag_path("common/render/symbol/flag/emblem_0100_f.png"),
            {
                "team_id": 100,
                "variant": "F",
                "resolution": "full",
                "source_path": "common/render/symbol/flag/emblem_0100_f.png",
            },
        )
        self.assertEqual(
            parse_flag_path("common/render/symbol/flag/emblem_0101_r_l.PNG"),
            {
                "team_id": 101,
                "variant": "R",
                "resolution": "low",
                "source_path": "common/render/symbol/flag/emblem_0101_r_l.PNG",
            },
        )

    def test_rejects_non_team_or_wrong_extension_paths(self):
        self.assertIsNone(parse_flag_path("common/render/symbol/emblemLc/emb_0001.png"))
        self.assertIsNone(parse_flag_path("common/render/symbol/flag/emblem_0100.png"))
        self.assertIsNone(parse_flag_path("common/render/symbol/flag/emblem_0_f.png"))
        self.assertIsNone(parse_flag_path("common/render/symbol/flag/emblem_0100_f.dds"))

    def test_generates_safe_paths_with_distinct_f_and_r_variants(self):
        full = {"team_id": 100, "variant": "F", "resolution": "full"}
        low = {"team_id": 100, "variant": "F", "resolution": "low"}
        licensed = {"team_id": 101, "variant": "R", "resolution": "full"}
        self.assertEqual(output_pack_path(full), "flags/100/F.png")
        self.assertEqual(output_pack_path(low), "flags/100/F_low.png")
        self.assertEqual(output_pack_path(licensed), "flags/101/R.png")

    def test_rejects_invalid_output_metadata(self):
        for row in (
            {"team_id": 0, "variant": "F", "resolution": "full"},
            {"team_id": 100, "variant": "X", "resolution": "full"},
            {"team_id": 100, "variant": "F", "resolution": "preview"},
        ):
            with self.subTest(row=row), self.assertRaises(TeamFlagPackError):
                output_pack_path(row)


if __name__ == "__main__":
    unittest.main()
