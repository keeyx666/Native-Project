import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_hair100117_restpose_glb_export import (
    ExportError, remap_local_influences, validate_glb, write_glb,
)


class Hair100117RestPoseTests(unittest.TestCase):
    def test_local_mesh_group_maps_to_six_entry_model_palette(self):
        joints, weights = remap_local_influences([0, 2, 4], [0.2, 0.3, 0.5],
                                                [5, 2, 4, 1, 3], palette_size=6)
        self.assertEqual(joints, [5, 4, 3, 0])
        self.assertEqual(weights, [0.2, 0.3, 0.5, 0.0])

    def test_palette_index_outside_six_bone_hair_palette_rejected(self):
        with self.assertRaises(ExportError):
            remap_local_influences([0, 1], [0.5, 0.5], [2, 6], palette_size=6)

    def test_invalid_weights_rejected(self):
        with self.assertRaises(ExportError):
            remap_local_influences([0, 1], [0.3, 0.3], [0, 1], palette_size=6)

    def test_glb_container_preserves_two_weighted_and_one_static_hair_mesh(self):
        with tempfile.TemporaryDirectory() as td:
            path = Path(td) / "hair.glb"
            document = {
                "asset": {"version": "2.0"},
                "nodes": ([{"name": f"joint-{i}"} for i in range(6)]
                          + [{"name": "hair-mesh-0", "mesh": 0, "skin": 0},
                             {"name": "hair-mesh-1", "mesh": 1, "skin": 0},
                             {"name": "hair-mesh-2-static", "mesh": 2}]),
                "skins": [{"joints": [0, 1, 2, 3, 4, 5]}],
                "meshes": [{"name": "hair-1"}, {"name": "hair-2"}, {"name": "hair-static"}],
                "accessors": [{"bufferView": 0, "componentType": 5126,
                               "count": 1, "type": "SCALAR"}],
                "bufferViews": [{"buffer": 0, "byteOffset": 0, "byteLength": 4}],
            }
            write_glb(document, bytearray(b"\\x00\\x00\\x00\\x00"), path)
            result = validate_glb(path)
            self.assertTrue(result["valid"])
            self.assertEqual(result["joints"], 6)
            self.assertEqual(result["meshes"], 3)


if __name__ == "__main__":
    unittest.main()
