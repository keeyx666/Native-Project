import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_stadium_st029_assembly import combine_static_models
from tools.pes_model.pes18_stadium_static_glb_export import build_glb_document, write_glb, validate_glb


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
        "validated": True,
        "model_version": 19,
        "bone_name_count": 1 if skinned else 0,
        "bone_matrix_count": 1 if skinned else 0,
        "geometries": [geometry],
        "meshes": [{"geometry_index": 0, "material_pointer_nonzero": True}],
    }


class StaticStadiumAssemblyTests(unittest.TestCase):
    def test_combines_component_models_and_preserves_source_indices(self):
        combined = combine_static_models([
            ("st029/model/st_back1.model", sample_model()),
            ("st029/model/st_front1.model", sample_model()),
        ])
        self.assertEqual(len(combined["geometries"]), 2)
        self.assertEqual([m["geometry_index"] for m in combined["meshes"]], [0, 1])
        self.assertEqual([m["source_mesh_index"] for m in combined["meshes"]], [0, 0])
        self.assertEqual(combined["geometries"][1]["source_model"], "st029/model/st_front1.model")
        document, binary, report = build_glb_document(combined, "st029/static-stadium-assembly")
        self.assertEqual(report["mesh_count"], 2)
        self.assertEqual(report["vertex_count"], 8)
        self.assertEqual(report["triangle_count"], 4)
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "st029-assembly.glb"
            write_glb(document, binary, output)
            validation = validate_glb(output)
            self.assertTrue(validation["valid"])
            self.assertEqual(validation["mesh_count"], 2)

    def test_refuses_a_skinned_component(self):
        with self.assertRaisesRegex(ValueError, "not eligible for static stadium assembly"):
            combine_static_models([("st029/model/skinned.model", sample_model(skinned=True))])

    def test_refuses_empty_assemblies(self):
        with self.assertRaisesRegex(ValueError, "no stadium source models"):
            combine_static_models([])


if __name__ == "__main__":
    unittest.main()
