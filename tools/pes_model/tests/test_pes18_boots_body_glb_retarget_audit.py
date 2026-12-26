import unittest

from tools.pes_model.pes18_boots_body_glb_retarget_audit import (
    RetargetAuditError,
    audit_body_retarget_candidate,
)


IDENTITY = [
    [1.0, 0.0, 0.0, 0.0],
    [0.0, 1.0, 0.0, 0.0],
    [0.0, 0.0, 1.0, 0.0],
    [0.0, 0.0, 0.0, 1.0],
]


def translated(x):
    value = [row[:] for row in IDENTITY]
    value[0][3] = x
    return value


def source_skeleton():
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


def body_graph():
    nodes = [
        {"name": "dsk_hip", "children": [1, 4]},
        {"name": "sk_thigh_l", "children": [2]},
        {"name": "sk_leg_l", "children": [3]},
        {"name": "sk_foot_l"},
        {"name": "sk_thigh_r", "children": [5]},
        {"name": "sk_leg_r", "children": [6]},
        {"name": "sk_foot_r"},
        {"name": "dsk_toe_l"},
        {"name": "dsk_toe_r"},
        {"name": "dsk_foot_l"},
    ]
    parents = {1: 0, 2: 1, 3: 2, 4: 0, 5: 4, 6: 5}
    left = translated(0.12)
    right = translated(-0.12)
    world = {
        0: IDENTITY,
        1: left,
        2: left,
        3: left,
        4: right,
        5: right,
        6: right,
        7: left,
        8: right,
        9: left,
    }
    by_name = {node["name"]: index for index, node in enumerate(nodes)}
    return {
        "nodes": nodes,
        "parents": parents,
        "world": world,
        "by_name": by_name,
        "sha256": "synthetic",
        "bytes": 1,
    }


def synthetic_model():
    names = [
        "sk_leg_l", "sk_foot_l", "sk_leg_r", "sk_foot_r",
        "dsk_toe_l", "dsk_toe_r", "dsk_foot_r", "dsk_foot_l",
    ]
    rows = []
    for name in names:
        rows.append({"bone_name": name, "raw_float32_values": [
            1.0, 0.0, 0.0, 0.0,
            0.0, 1.0, 0.0, 0.0,
            0.0, 0.0, 1.0, 0.0,
        ]})
    return {
        "bone_names": names,
        "bone_matrices_in_file_order": rows,
        "geometries": [{
            "vertex_count": 8,
            "_positions": [
                [-0.10, 0.02, 0.04], [-0.08, 0.03, 0.05],
                [0.10, 0.02, 0.04], [0.08, 0.03, 0.05],
                [-0.12, 0.04, 0.06], [0.12, 0.04, 0.06],
                [0.09, 0.05, 0.07], [-0.09, 0.05, 0.07],
            ],
            "_weights": [[1.0, 0.0] for _ in range(8)],
            "_boneids": [[index, 0] for index in range(8)],
            "_face_indices": [0, 1, 2, 3, 4, 5],
        }],
        "meshes": [{
            "geometry_index": 0,
            "bone_group_global_ids": list(range(8)),
        }],
    }


class BootsBodyGlbRetargetAuditTests(unittest.TestCase):
    def test_candidate_maps_all_rest_joints_and_keeps_left_right_weights_separate(self):
        report = audit_body_retarget_candidate(
            synthetic_model(), body_graph(), source_skeleton()
        )
        self.assertEqual(report["status"], "REST_FRAME_RETARGET_CANDIDATE")
        self.assertEqual(report["joint_mapping"]["mapped_joint_count"], 8)
        self.assertEqual(report["joint_mapping"]["exact_name_match_count"], 7)
        self.assertEqual(report["joint_mapping"]["rest_bind_alias_candidate_count"], 1)
        alias = report["joint_mapping"]["aliases"][0]
        self.assertEqual(alias["boot_joint"], "dsk_foot_r")
        self.assertEqual(alias["body_glb_joint"], "sk_foot_r")
        self.assertEqual(report["per_side_rest_corrections"]["left"]["joint_count"], 4)
        self.assertEqual(report["per_side_rest_corrections"]["right"]["joint_count"], 4)
        self.assertTrue(report["body_hierarchy"]["exact_name_joint_parent_chains_preserved"])
        self.assertTrue(report["weight_side_partition"]["all_vertices_are_side_isolated"])
        self.assertEqual(
            report["weight_side_partition"]["total_vertex_side_counts"],
            {"left": 4, "right": 4},
        )
        self.assertTrue(report["cpu_candidate_rest_frame"]["within_tolerance"])
        self.assertFalse(report["gates"]["dsk_foot_r_animation_alias_verified"])
        self.assertFalse(report["gates"]["production_asset_approved"])

    def test_mixed_left_right_vertex_rejects_single_per_side_rest_correction(self):
        model = synthetic_model()
        model["geometries"][0]["_weights"][0] = [0.5, 0.5]
        model["geometries"][0]["_boneids"][0] = [0, 2]
        report = audit_body_retarget_candidate(model, body_graph(), source_skeleton())
        self.assertEqual(report["status"], "REST_FRAME_RETARGET_REJECTED")
        self.assertFalse(report["weight_side_partition"]["all_vertices_are_side_isolated"])
        self.assertGreater(report["weight_side_partition"]["total_mixed_side_vertex_count"], 0)
        self.assertFalse(report["cpu_candidate_rest_frame"]["within_tolerance"])

    def test_dsk_foot_right_alias_is_rejected_when_rest_bind_differs(self):
        model = synthetic_model()
        model["bone_matrices_in_file_order"][6]["raw_float32_values"][3] = 0.25
        with self.assertRaises(RetargetAuditError):
            audit_body_retarget_candidate(model, body_graph(), source_skeleton())

    def test_exact_name_parent_chain_mismatch_does_not_pass_rest_candidate(self):
        graph = body_graph()
        graph["parents"] = {}
        report = audit_body_retarget_candidate(
            synthetic_model(), graph, source_skeleton()
        )
        self.assertEqual(report["status"], "REST_FRAME_RETARGET_REJECTED")
        self.assertFalse(report["body_hierarchy"]["exact_name_joint_parent_chains_preserved"])


if __name__ == "__main__":
    unittest.main()
