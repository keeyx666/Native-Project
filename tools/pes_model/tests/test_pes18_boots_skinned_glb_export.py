import json
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_boots_skinned_glb_export import (
    BootsSkinExportError,
    build_diagnostic_glb,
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
            self.assertEqual(report["source_model"]["bone_count"], 2)
            self.assertEqual(report["geometry"]["vertex_count"], 3)
            self.assertLessEqual(report["geometry"]["max_cpu_candidate_rest_pose_error"], 1e-7)
            self.assertFalse(report["gates"]["animation_retargeting_verified"])
            self.assertFalse(report["gates"]["production_asset_approved"])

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
