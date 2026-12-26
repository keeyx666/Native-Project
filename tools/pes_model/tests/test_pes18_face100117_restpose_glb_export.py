import json
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_face100117_restpose_glb_export import (
    ExportError, affine4, inverse_affine, remap_local_influences,
    validate_glb, write_glb,
)


class Face100117RestPoseExportTests(unittest.TestCase):
    def test_affine_identity_is_its_own_inverse(self):
        identity = [1.0,0.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,0.0,1.0,0.0]
        self.assertEqual(inverse_affine(identity), identity)
        self.assertEqual(affine4(identity)[3], [0.0,0.0,0.0,1.0])

    def test_local_indices_are_mapped_through_mesh_palette_and_padded(self):
        joints, weights = remap_local_influences([1,3],[0.6,0.4],[7,4,9,2])
        self.assertEqual(joints, [4,2,0,0])
        self.assertEqual(weights, [0.6,0.4,0.0,0.0])

    def test_weighted_index_outside_local_group_fails_closed(self):
        with self.assertRaises(ExportError):
            remap_local_influences([4,0],[0.5,0.5],[7,4,9,2])

    def test_invalid_weight_sum_fails_closed(self):
        with self.assertRaises(ExportError):
            remap_local_influences([0,1],[0.2,0.2],[7,4])

    def test_glb_container_round_trip_keeps_38_joint_palette_and_four_meshes(self):
        with tempfile.TemporaryDirectory() as td:
            path = Path(td) / "sample.glb"
            doc = {
                "asset":{"version":"2.0"},
                "skins":[{"joints":list(range(1,39))}],
                "meshes":[{"name":str(i)} for i in range(4)],
                "accessors":[{"bufferView":0,"componentType":5126,"count":1,"type":"SCALAR"}],
                "bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":4}],
                "nodes":[{"name":"root"}],
            }
            write_glb(doc, bytearray(b"\\0\\0\\0\\0"), path)
            result = validate_glb(path)
            self.assertTrue(result["valid"])
            self.assertEqual(result["joints"], 38)
            self.assertEqual(result["meshes"], 4)


if __name__ == "__main__":
    unittest.main()
