import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
REPORT = ROOT / "docs/phases/data/PHASE403_PES18_X360_FACE_WORD16BE_ROTATION_DELTA_SKINNING_CANDIDATE.json"

class Phase403RotationDeltaEvidenceTests(unittest.TestCase):
    """Checks pinned evidence metadata; does not re-run binary asset skinning."""
    @classmethod
    def setUpClass(cls):
        cls.data = json.loads(REPORT.read_text(encoding="utf-8"))

    def test_complete_word16be_quaternion_coverage(self):
        q = self.data["word16be_quaternion_validation"]
        self.assertEqual(q["clip_count"], 181)
        self.assertEqual(q["quaternion_channel_count"], 5792)
        self.assertEqual(q["dynamic_channel_count"], 4871)
        self.assertEqual(q["static_channel_count"], 921)
        self.assertEqual(q["quaternion_key_count"], 134437)
        self.assertEqual(q["dynamic_tracks_ending_exactly_at_frame_count"], 4871)
        self.assertEqual(q["decode_error_count"], 0)
        self.assertLess(q["max_unit_norm_error"], 1e-12)

    def test_face_sample_and_weight_stream_are_bounded(self):
        face = self.data["face_v19_sample"]
        self.assertEqual(face["model_bone_count"], 40)
        self.assertEqual(face["mesh_vertex_counts"], [1374, 134, 40, 710])
        self.assertEqual(face["total_vertex_count"], 2258)
        self.assertTrue(face["all_positions_and_weights_finite"])
        self.assertLess(face["max_weight_sum_abs_error"], 1e-6)
        self.assertLess(face["max_inverse_bind_identity_error"], 1e-6)
        self.assertLess(face["candidate_render_local_recomposition_error"], 1e-6)
        self.assertFalse(face["candidate_hierarchy_approved"])

    def test_rotation_delta_candidate_sweep_stays_finite_and_bounded(self):
        sweeps = self.data["sample_clip_sweeps"]
        expected_frames = {
            "base_normal.gani": 1,
            "neut.gani": 101,
            "add_eyeblink_single.gani": 9,
            "base_g_head_kutiake.gani": 49,
            "bitter_brwnit_talk_blink.gani": 196,
        }
        self.assertEqual(set(sweeps), set(expected_frames))
        for clip, expected in expected_frames.items():
            row = sweeps[clip]
            self.assertEqual(row["evaluated_frames"], expected, clip)
            self.assertGreater(row["max_displacement_mm"], 0)
            self.assertLess(row["max_displacement_mm"], 30.0, clip)
            self.assertLess(row["rms_peak_mm"], 10.0, clip)
            self.assertEqual(sum(x["vertex_count"] for x in row["mesh_peak"]), 2258)

    def test_blink_curves_are_near_symmetric(self):
        blink = self.data["blink_curve_symmetry"]
        self.assertLess(blink["max_upper_curve_difference_degrees"], 3.0)
        self.assertLess(blink["max_lower_curve_difference_degrees"], 1.0)
        self.assertEqual(len(blink["upper_right_delta_degrees"]), 9)
        self.assertEqual(len(blink["upper_left_delta_degrees"]), 9)

    def test_candidate_never_approves_production_playback(self):
        candidate = self.data["pose_candidate"]
        self.assertFalse(candidate["source_vector_tracks_applied"])
        self.assertFalse(candidate["ask_32x4_block_applied"])
        self.assertFalse(candidate["production_playback_approved"])
        self.assertGreater(candidate["rejected_absolute_rotation_replacement"]["base_normal_max_displacement_mm"], 300)
        self.assertIn("Keep app playback_ready false", self.data["decision"])

if __name__ == "__main__":
    unittest.main(verbosity=2)
