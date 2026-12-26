import json
import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_merge_player100117_body_face_hair_glb import (
    MergeError,
    merge_assets,
    read_glb,
    validate_merged_glb,
    write_glb,
)


def make_source(path: Path, joint_names, mesh_count: int, material_count: int, static_mesh_indices=()):
    joint_count = len(joint_names)
    mesh_nodes = list(range(1 + joint_count, 1 + joint_count + mesh_count))
    nodes = [{"name": "SOURCE_ROOT", "children": list(range(1, 1 + joint_count)) + mesh_nodes}]
    nodes.extend({"name": name, "matrix": [
        1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0,
        0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0
    ]} for name in joint_names)
    nodes.extend(
        ({"name": f"mesh_node_{i}", "mesh": i}
         if i in static_mesh_indices else {"name": f"mesh_node_{i}", "mesh": i, "skin": 0})
        for i in range(mesh_count)
    )
    position_bytes = struct.pack("<9f", 0.0,0.0,0.0, 1.0,0.0,0.0, 0.0,1.0,0.0)
    ibm_bytes = bytes(64 * joint_count)
    binary = bytearray(position_bytes + ibm_bytes)
    doc = {
        "asset": {"version": "2.0"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": nodes,
        "skins": [{"name": "source_skin", "joints": list(range(1, 1 + joint_count)),
                   "inverseBindMatrices": 1}],
        "meshes": [{"name": f"mesh_{i}", "primitives": [
            {"attributes": {"POSITION": 0}, "material": i}
        ]} for i in range(mesh_count)],
        "materials": [{"name": f"mat_{i}"} for i in range(material_count)],
        "accessors": [
            {"bufferView": 0, "componentType": 5126, "count": 3, "type": "VEC3"},
            {"bufferView": 1, "componentType": 5126, "count": joint_count, "type": "MAT4"},
        ],
        "bufferViews": [
            {"buffer": 0, "byteOffset": 0, "byteLength": len(position_bytes)},
            {"buffer": 0, "byteOffset": len(position_bytes), "byteLength": len(ibm_bytes)},
        ],
    }
    write_glb(doc, binary, path)


class BodyFaceHairMergeTests(unittest.TestCase):
    def test_merges_body_face_and_hair_without_collapsing_source_skins(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            body_names = ["sk_chest", "sk_neck", "dsk_clavicle_l",
                          "dsk_clavicle_r", "dsk_neckback"]
            face_names = body_names + ["sk_head", "dsk_scm", "skf_jaw"] + [
                f"skf_extra_{i}" for i in range(30)
            ]
            hair_names = ["sk_chest", "sk_neck", "sk_head", "dsk_neckback",
                          "dsk_scm", "skf_jaw"]
            body = root / "body.glb"
            face = root / "face.glb"
            hair = root / "hair.glb"
            output = root / "merged.glb"
            report_path = root / "merged.json"
            make_source(body, body_names, 1, 1)
            make_source(face, face_names, 4, 4)
            make_source(hair, hair_names, 3, 3, static_mesh_indices=(0,))

            report = merge_assets(body, face, hair, output, report_path)
            validation = validate_merged_glb(output)
            merged, _ = read_glb(output)
            self.assertEqual(validation["meshes"], 8)
            self.assertEqual(validation["skins"], 3)
            self.assertEqual(validation["skin_joint_counts"], [5, 38, 6])
            self.assertEqual(report["skeleton"]["face_added_joint_node_count"], 33)
            self.assertEqual(len(merged["scenes"][0]["nodes"]), 1)
            self.assertEqual(json.loads(report_path.read_text())["status"],
                             "DIAGNOSTIC_BODY_FACE_HAIR_RESTPOSE_MERGED")

    def test_rejects_unverified_face_anchor_set(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            body_names = ["sk_chest", "sk_neck", "dsk_clavicle_l", "dsk_neckback"]
            face_names = body_names + ["sk_head", "dsk_scm", "skf_jaw"] + [
                f"skf_extra_{i}" for i in range(31)
            ]
            hair_names = ["sk_chest", "sk_neck", "sk_head", "dsk_neckback",
                          "dsk_scm", "skf_jaw"]
            body, face, hair = root/"body.glb", root/"face.glb", root/"hair.glb"
            make_source(body, body_names, 1, 1)
            make_source(face, face_names, 4, 4)
            make_source(hair, hair_names, 3, 3, static_mesh_indices=(0,))
            with self.assertRaises(MergeError):
                merge_assets(body, face, hair, root/"out.glb", root/"out.json")


if __name__ == "__main__":
    unittest.main()
