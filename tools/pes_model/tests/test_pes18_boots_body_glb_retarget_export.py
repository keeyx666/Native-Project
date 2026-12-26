import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_boots_body_glb_retarget_audit import RetargetAuditError
from tools.pes_model.pes18_boots_body_glb_retarget_export import (
    BootsBodyGlbExportError,
    export_combined_diagnostic_glb,
    read_glb,
)
from tools.pes_model.pes18_playersuit_skin_glb_export import write_glb


IDENTITY_3X4 = [
    1.0, 0.0, 0.0, 0.0,
    0.0, 1.0, 0.0, 0.0,
    0.0, 0.0, 1.0, 0.0,
]


def skeleton_records():
    rows = [
        ("dsk_hip", -1),
        ("sk_thigh_l", 0),
        ("sk_leg_l", 1),
        ("sk_foot_l", 2),
        ("sk_thigh_r", 0),
        ("sk_leg_r", 4),
        ("sk_foot_r", 5),
        ("dsk_toe_l", -1),
        ("dsk_toe_r", -1),
        ("dsk_foot_l", -1),
        ("dsk_foot_r", -1),
    ]
    return [
        {"name": name, "index": index, "parent_index": parent}
        for index, (name, parent) in enumerate(rows)
    ]


def synthetic_model():
    names = [
        "sk_leg_l", "sk_foot_l", "sk_leg_r", "sk_foot_r",
        "dsk_toe_l", "dsk_toe_r", "dsk_foot_r", "dsk_foot_l",
    ]
    matrices = [
        {"bone_name": name, "raw_float32_values": IDENTITY_3X4[:]}
        for name in names
    ]
    positions = [
        [-0.10, 0.02, 0.04], [-0.08, 0.03, 0.05],
        [-0.06, 0.04, 0.06], [-0.04, 0.05, 0.07],
        [0.10, 0.02, 0.04], [0.08, 0.03, 0.05],
        [0.06, 0.04, 0.06], [0.04, 0.05, 0.07],
    ]
    return {
        "validated": True,
        "model_version": 19,
        "bone_names": names,
        "bone_matrices_in_file_order": matrices,
        "geometry_count": 1,
        "geometries": [{
            "vertex_count": len(positions),
            "_positions": positions,
            "_normals": [[0.0, 0.0, 1.0] for _ in positions],
            "_uvs": [[0.0, 0.0] for _ in positions],
            "_weights": [[1.0, 0.0] for _ in positions],
            "_boneids": [[index, 0] for index in range(len(positions))],
            "_face_indices": [0, 1, 2, 3, 4, 5],
        }],
        "meshes": [{
            "geometry_index": 0,
            "bone_group_global_ids": list(range(len(names))),
            "bone_group_names": names[:],
            "material_pointer_nonzero": True,
        }],
        "mesh_count": 1,
    }


def write_body_glb(path, *, add_dsk_foot_r_node=False):
    root_name = "PES18_PLAYER_100117_BODY_FACE_HAIR_DIAGNOSTIC_ROOT"
    nodes = [
        {"name": root_name, "children": [1, 8, 9, 10] + ([11] if add_dsk_foot_r_node else [])},
        {"name": "dsk_hip", "children": [2, 5]},
        {"name": "sk_thigh_l", "children": [3], "translation": [0.12, 0.0, 0.0]},
        {"name": "sk_leg_l", "children": [4]},
        {"name": "sk_foot_l"},
        {"name": "sk_thigh_r", "children": [6], "translation": [-0.12, 0.0, 0.0]},
        {"name": "sk_leg_r", "children": [7]},
        {"name": "sk_foot_r"},
        {"name": "dsk_toe_l", "translation": [0.12, 0.0, 0.0]},
        {"name": "dsk_toe_r", "translation": [-0.12, 0.0, 0.0]},
        {"name": "dsk_foot_l", "translation": [0.12, 0.0, 0.0]},
    ]
    if add_dsk_foot_r_node:
        nodes.append({"name": "dsk_foot_r", "translation": [-0.12, 0.0, 0.0]})
    document = {
        "asset": {"version": "2.0", "generator": "synthetic BODY GLB fixture"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": nodes,
        "meshes": [],
        "skins": [],
        "materials": [],
        "accessors": [],
        "bufferViews": [],
        "buffers": [{"byteLength": 0}],
    }
    write_glb(document, bytearray(), path)


class BootsBodyGlbRetargetExportTests(unittest.TestCase):
    def test_exports_boot_meshes_using_existing_body_joint_nodes(self):
        with tempfile.TemporaryDirectory() as temp:
            body = Path(temp) / "body.glb"
            output = Path(temp) / "body-boots-diagnostic.glb"
            write_body_glb(body)
            report = export_combined_diagnostic_glb(
                synthetic_model(), skeleton_records(), body, output, pin_body_source=False
            )
            self.assertTrue(output.is_file())
            self.assertEqual(report["status"], "BODY_PLUS_BOOTS_DIAGNOSTIC_RESTPOSE_EXPORTED")
            self.assertEqual(report["source_boots"]["vertex_count"], 8)
            self.assertEqual(report["source_boots"]["triangle_count"], 2)
            self.assertEqual(report["combined_skin"]["boot_palette_joint_count"], 8)
            self.assertEqual(report["combined_skin"]["unique_body_joint_count"], 7)
            self.assertLessEqual(report["combined_skin"]["max_correction_spread"], 5e-5)
            self.assertLessEqual(report["combined_skin"]["max_cpu_combined_glb_rest_pose_error"], 5e-5)
            self.assertFalse(report["gates"]["dsk_foot_r_animation_alias_verified"])
            self.assertFalse(report["gates"]["production_asset_approved"])

            document, _ = read_glb(output)
            self.assertEqual(len(document["skins"]), 1)
            self.assertEqual(len(document["meshes"]), 1)
            root = document["nodes"][0]
            boot_nodes = [index for index in root["children"] if document["nodes"][index].get("skin") == 0]
            self.assertEqual(len(boot_nodes), 1)
            self.assertEqual(document["skins"][0]["joints"], list(dict.fromkeys(document["skins"][0]["joints"])))
            self.assertEqual(len(document["skins"][0]["joints"]), 7)
            self.assertEqual(document["nodes"][boot_nodes[0]]["mesh"], 0)

    def test_rejects_when_per_side_corrections_are_not_stable(self):
        model = synthetic_model()
        model["bone_matrices_in_file_order"][0]["raw_float32_values"][3] = 0.4
        with tempfile.TemporaryDirectory() as temp:
            body = Path(temp) / "body.glb"
            output = Path(temp) / "body-boots-diagnostic.glb"
            write_body_glb(body)
            with self.assertRaises(BootsBodyGlbExportError):
                export_combined_diagnostic_glb(
                    model, skeleton_records(), body, output, pin_body_source=False
                )

    def test_rejects_duplicate_boot_bind_alias_matrices(self):
        model = synthetic_model()
        model["bone_matrices_in_file_order"][6]["raw_float32_values"][3] = 0.2
        with tempfile.TemporaryDirectory() as temp:
            body = Path(temp) / "body.glb"
            output = Path(temp) / "body-boots-diagnostic.glb"
            write_body_glb(body)
            with self.assertRaises(RetargetAuditError):
                export_combined_diagnostic_glb(
                    model, skeleton_records(), body, output, pin_body_source=False
                )


if __name__ == "__main__":
    unittest.main()
