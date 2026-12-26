import json
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_boots_skinned_glb_export import (
    BootsSkinExportError,
    build_diagnostic_glb,
    compare_side_bind_corrections,
)


def synthetic_model():
    identity = [
        1.0, 0.0, 0.0, 0.0,
        0.0, 1.0, 0.0, 0.0,
        0.0, 0.0, 1.0, 0.0,
    ]
    return {
        "validated": True,
        "model_version": 19,
        "bone_names": ["sk_leg_l", "sk_foot_l"],
        "bone_matrices_in_file_order": [
            {"bone_name": "sk_leg_l", "raw_float32_values": identity},
            {"bone_name": "sk_foot_l", "raw_float32_values": identity},
        ],
        "geometries": [{
            "vertex_count": 3,
            "_positions": [[0.0, 0.0, 0.0], [1.0, 0.0, 0.0], [0.0, 1.0, 0.0]],
            "_normals": [[0.0, 0.0, 1.0]] * 3,
            "_uvs": [[0.0, 0.0], [1.0, 0.0], [0.0, 1.0]],
            "_weights": [[1.0, 0.0], [0.0, 1.0], [0.5, 0.5]],
            "_boneids": [[0, 1], [0, 1], [0, 1]],
            "_face_indices": [0, 1, 2],
        }],
        "meshes": [{
            "geometry_index": 0,
            "bone_group_global_ids": [0, 1],
            "bone_group_names": ["sk_leg_l", "sk_foot_l"],
            "material_pointer_nonzero": True,
        }],
    }


class BootsSkinnedGlbExportTests(unittest.TestCase):
    def test_exports_rigged_rest_pose_glb_and_preserves_source_vertices(self):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "boots-diagnostic.glb"
            report = build_diagnostic_glb(synthetic_model(), output)
            self.assertTrue(output.is_file())
            self.assertTrue(report["glb"]["valid"])
            self.assertEqual(report["glb"]["skin_count"], 1)
            self.assertTrue(report["glb"]["semantic_valid"])
            self.assertEqual(report["glb"]["joint_count"], 2)
            self.assertEqual(report["glb"]["primitive_count"], 1)
            self.assertEqual(report["source_model"]["bone_count"], 2)
            self.assertEqual(report["geometry"]["vertex_count"], 3)
            self.assertLessEqual(report["geometry"]["max_cpu_candidate_rest_pose_error"], 1e-7)
            self.assertFalse(report["gates"]["animation_retargeting_verified"])
            self.assertFalse(report["gates"]["production_asset_approved"])

    def test_left_and_right_body_bind_corrections_are_tested_separately(self):
        identity = [
            [1.0, 0.0, 0.0, 0.0],
            [0.0, 1.0, 0.0, 0.0],
            [0.0, 0.0, 1.0, 0.0],
            [0.0, 0.0, 0.0, 1.0],
        ]
        left = [row[:] for row in identity]
        right = [row[:] for row in identity]
        left[0][3] = 0.12
        right[0][3] = -0.12
        boot = {
            "sk_leg_l": identity, "sk_foot_l": identity, "dsk_toe_l": identity, "dsk_foot_l": identity,
            "sk_leg_r": identity, "sk_foot_r": identity, "dsk_toe_r": identity,
            "dsk_foot_r": identity,
        }
        body = {
            "sk_leg_l": left, "sk_foot_l": left, "dsk_toe_l": left, "dsk_foot_l": left,
            "sk_leg_r": right, "sk_foot_r": right, "dsk_toe_r": right,
        }
        report = compare_side_bind_corrections(boot, body)
        self.assertTrue(report["both_sides_have_stable_rest_correction"])
        self.assertEqual(report["left"]["match_count"], 4)
        self.assertEqual(report["right"]["match_count"], 3)
        self.assertLessEqual(report["left"]["max_correction_spread"], 1e-8)
        self.assertLessEqual(report["right"]["max_correction_spread"], 1e-8)
        self.assertEqual(report["body_glb_missing_boot_bones"], ["dsk_foot_r"])

    def test_rejects_skinned_geometry_without_local_bone_group(self):
        model = synthetic_model()
        model["meshes"][0]["bone_group_global_ids"] = []
        with tempfile.TemporaryDirectory() as temp:
            with self.assertRaises(BootsSkinExportError):
                build_diagnostic_glb(model, Path(temp) / "bad.glb")

    def test_rejects_weight_sum_zero(self):
        model = synthetic_model()
        model["geometries"][0]["_weights"][0] = [0.0, 0.0]
        with tempfile.TemporaryDirectory() as temp:
            with self.assertRaises(BootsSkinExportError):
                build_diagnostic_glb(model, Path(temp) / "bad.glb")


if __name__ == "__main__":
    unittest.main()
