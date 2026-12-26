import math
import unittest
from unittest.mock import patch

import tools.pes_model.pes18_x360_phase400_frig_mask_gani_crosswalk as crosswalk
from tools.pes_model.pes18_x360_phase400_frig_mask_gani_crosswalk import (
    mask_activity_coverage, quaternion_changed_units, vector_changed_units,
)


def qz(degrees):
    half = math.radians(degrees) / 2.0
    return (0.0, 0.0, math.sin(half), math.cos(half))


class FrigMaskGaniCrosswalkTests(unittest.TestCase):
    def test_quaternion_activity_is_measured_against_base_normal(self):
        baseline = {2: qz(1.5), 15: qz(25.0)}
        clip = {
            "label": "fixture.gani",
            "quaternion_channels": [
                {"unit_index": 2, "quaternions_xyzw": [qz(1.5), qz(1.5)]},
                {"unit_index": 15, "quaternions_xyzw": [qz(25.0), qz(26.0)]},
            ],
        }
        changed = quaternion_changed_units(clip, baseline, 0.5)
        self.assertEqual(set(changed), {15})
        self.assertAlmostEqual(changed[15], 1.0, places=4)

    def test_raw_vector_activity_is_delta_from_base_normal(self):
        baseline = {14: [(0.1, 0.2, 0.3)], 15: [(0.0, 0.0, 0.0)]}
        current = {14: [(0.1, 0.2, 0.3), (0.2, 0.2, 0.3)], 15: [(0.0, 0.0, 0.0)]}
        changed = vector_changed_units(current, baseline, 0.001)
        self.assertEqual(set(changed), {14})
        self.assertAlmostEqual(changed[14], 0.1, places=6)

    def test_mirror_masks_are_disjoint_and_eyelids_belong_to_a_side(self):
        masks = {
            "Eye": {3, 4, 5, 6, 9, 10, 14, 15, 16, 17, 18},
            "Eyelid": {9, 10, 15, 16, 17, 18},
            "Mouth": {2, 11, 12, 13, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30},
            "MirrorL": {3, 5, 7, 10, 11, 16, 18, 20, 22, 24, 26, 29},
            "MirrorR": {4, 6, 8, 9, 12, 15, 17, 21, 23, 25, 28, 30},
        }
        self.assertEqual(masks["MirrorL"] & masks["MirrorR"], set())
        self.assertEqual(len(masks["MirrorL"] | masks["MirrorR"]), 24)
        self.assertTrue(masks["Eyelid"] <= (masks["MirrorL"] | masks["MirrorR"]))

    def test_eye_group_covers_glabella_vector_unit(self):
        masks = {
            "Eye": {3, 4, 5, 6, 9, 10, 14, 15, 16, 17, 18},
            "Eyelid": {9, 10, 15, 16, 17, 18},
            "Mouth": {2, 11, 12, 13, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30},
            "MirrorL": {3, 5, 7, 10, 11, 16, 18, 20, 22, 24, 26, 29},
            "MirrorR": {4, 6, 8, 9, 12, 15, 17, 21, 23, 25, 28, 30},
        }
        result = mask_activity_coverage({15, 16}, {14, 15}, masks)
        self.assertEqual(result["quaternion_outside"], [])
        self.assertEqual(result["vector_outside"], [])

    def test_eye_group_covers_glabella_vector_unit(self):
        masks = {"Eye": {3, 4, 5, 6, 9, 10, 14, 15, 16, 17, 18}}
        result = mask_activity_coverage({15, 16}, {14}, masks)
        self.assertEqual(result["vector_outside"], [])

    @patch.object(crosswalk, "decode_gani_transform_channels")
    def test_vector_units_use_shared_word16be_transform_decoder(self, decode):
        decode.return_value = {
            "vector_channels": [
                {
                    "unit_index": 10,
                    "vectors_xyz_source_units": [[0.1, -0.2, 0.3], [0.2, -0.3, 0.4]],
                }
            ]
        }
        decoded, decode_errors = crosswalk.decode_vector_units(b"fixture", "fixture.gani")
        self.assertEqual(decode_errors, 0)
        self.assertEqual(decoded[10], [(0.1, -0.2, 0.3), (0.2, -0.3, 0.4)])
        decode.assert_called_once_with(b"fixture", "fixture.gani")

    def test_only_root_head_and_nm_driver_are_exempt(self):
        masks = {"Eyelid": {9, 10, 15, 16, 17, 18}}
        result = mask_activity_coverage({0, 1, 31, 9}, {14}, masks)
        self.assertEqual(result["quaternion_outside"], [])
        self.assertEqual(result["vector_outside"], [14])


if __name__ == "__main__":
    unittest.main(verbosity=2)
