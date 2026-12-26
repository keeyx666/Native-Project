import json
import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_stadium_static_glb_export import (
    build_glb_document,
    write_glb,
    validate_glb,
)


def sample_model(*, skinned=False):
    geometry = {
        "vertex_count": 4,
        "skinning_present": skinned,
        "_weights": [[1.0, 0.0, 0.0, 0.0]] * 4 if skinned else None,
        "_boneids": [[0, 0, 0, 0]] * 4 if skinned else None,
        "_positions": [[-1.0, 0.0, -1.0], [1.0, 0.0, -1.0], [1.0, 0.0, 1.0], [-1.0, 0.0, 1.0]],
        "_normals": [[0.0, 1.0, 0.0]] * 4,
        "_uvs": [[0.0, 0.0], [1.0, 0.0], [1.0, 1.0], [0.0, 1.0]],
        "_face_indices": [0, 1, 2, 0, 2, 3],
    }
    return {
        "validated": True, "model_version": 19,
        "bone_name_count": 1 if skinned else 0,
        "bone_matrix_count": 1 if skinned else 0,
        "geometries": [geometry],
        "meshes": [{"geometry_index": 0, "material_pointer_nonzero": True}],
    }


class StaticStadiumGlbExportTests(unittest.TestCase):
    def test_builds_and_validates_glb_for_unskinned_model(self):
        model = sample_model()
        document, binary, report = build_glb_document(model, "common/bg/stadium/st001/model/st_back1.model")
        self.assertEqual(report["status"], "static_glb_exported_diagnostic_only")
        self.assertEqual(report["triangle_count"], 2)
        self.assertFalse(report["runtime_ready"])
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "stadium.glb"
            write_glb(document, binary, output)
            validation = validate_glb(output)
            self.assertTrue(validation["valid"])
            self.assertEqual(validation["mesh_count"], 1)

    def test_refuses_skinned_or_boned_models(self):
        with self.assertRaisesRegex(ValueError, "cannot enter the static stadium exporter"):
            build_glb_document(sample_model(skinned=True), "stadium.model")

    def test_refuses_out_of_range_indices(self):
        model = sample_model()
        model["geometries"][0]["_face_indices"] = [0, 1, 4]
        with self.assertRaisesRegex(ValueError, "outside vertex range"):
            build_glb_document(model, "stadium.model")

    def test_refuses_non_finite_positions(self):
        model = sample_model()
        model["geometries"][0]["_positions"][0][0] = float("nan")
        with self.assertRaisesRegex(ValueError, "non-finite"):
            build_glb_document(model, "stadium.model")


if __name__ == "__main__":
    unittest.main()
