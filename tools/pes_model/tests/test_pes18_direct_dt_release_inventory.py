import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_direct_dt_release_inventory import (
    DirectDtAuditError,
    build_report,
    summarize_entries,
)


class DirectDtPathInventoryTests(unittest.TestCase):
    def test_distinguishes_exact_pesdb_tables_from_uniform_team_sidecars(self):
        result = summarize_entries([
            {"path": "common/etc/pesdb/Player.bin", "file_size": 192},
            {"path": "common/etc/pesdb/PlayerAssignment.bin", "file_size": 16},
            {"path": "common/etc/pesdb/Team.bin", "file_size": 1400},
            {"path": "common/character0/model/character/uniform/team/1026/Team.bin", "file_size": 64},
        ])
        self.assertEqual(result["strict_pesdb_path_count"], 3)
        self.assertEqual(len(result["database_name_matches_outside_strict_pesdb_path"]), 4)

    def test_collects_animation_model_visual_and_nested_cpk_paths(self):
        result = summarize_entries([
            {"path": "common/character0/face/face_skel.ask"},
            {"path": "common/character0/face/face_clip.gani"},
            {"path": "common/character1/model/body/player.model"},
            {"path": "common/character1/texture/player.dds"},
            {"path": "common/character1/model/face/100001.cpk"},
        ])
        self.assertEqual(result["animation_or_skeleton_candidate_count"], 2)
        self.assertEqual(result["model_candidate_count"], 1)
        self.assertEqual(result["visual_asset_candidate_count"], 1)
        self.assertEqual(result["nested_cpk_candidate_count"], 1)

    def test_unsafe_paths_are_not_promoted_to_candidates(self):
        result = summarize_entries([
            {"path": "../common/etc/pesdb/Player.bin"},
            {"path": "/common/etc/pesdb/Team.bin"},
        ])
        self.assertEqual(result["strict_pesdb_path_count"], 0)
        self.assertEqual(result["unsafe_directory_path_count"], 2)

    def test_rejects_wrong_release_hash_before_attempting_cpk_parse(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "dt10_x36.cpk"
            path.write_bytes(b"not a CPK")
            with self.assertRaises(DirectDtAuditError):
                build_report(path, expected_size=9, expected_sha256="0" * 64)


if __name__ == "__main__":
    unittest.main()
