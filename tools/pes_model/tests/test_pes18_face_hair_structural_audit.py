import unittest

from tools.pes_model.pes18_face_hair_structural_audit import (
    analyze_hierarchy, compare_model_to_inverse_body_skl,
)


def skeleton(records):
    return {"records": records}


class FaceHairHierarchyAuditTests(unittest.TestCase):
    def test_bone_index_lanes_follow_trailing_weight_slots(self):
        from tools.pes_model.pes2018_model_structarray_probe import select_bone_index_lanes
        self.assertEqual(select_bone_index_lanes(bytes([9, 1, 7, 3]), 2), (7, 3))
        self.assertEqual(select_bone_index_lanes(bytes([9, 1, 7, 3]), 3), (1, 7, 3))
        self.assertEqual(select_bone_index_lanes(bytes([9, 1, 7, 3]), 4), (9, 1, 7, 3))
        with self.assertRaises(ValueError):
            select_bone_index_lanes(bytes([0, 1, 2, 3]), 1)

    def test_exact_parent_ancestor_coverage(self):
        model = {
            "validated": True,
            "model_version": 19,
            "bone_names": ["root", "head", "eye"],
            "bone_matrix_count": 3,
            "geometry_count": 1,
            "mesh_count": 1,
            "bone_matrices_in_file_order": [
                {"bone_name": "root", "values": [1.0] * 12},
                {"bone_name": "head", "values": [1.0] * 12},
                {"bone_name": "eye", "values": [1.0] * 12},
            ],
            "geometries": [{
                "vertex_count": 10,
                "triangle_count": 8,
                "skinning_present": True,
                "weight_sum_min": 1.0,
                "weight_sum_max": 1.0,
                "active_bone_index_histograms": [{
                    "active_local_to_global_bone_counts": {
                        "0:0:root": 10, "1:1:head": 5, "2:2:eye": 2
                    }
                }]
            }],
            "meshes": [{
                "geometry_index": 0,
                "bone_group_size": 3,
                "bone_group_names": ["root", "head", "eye"],
                "material_pointer_nonzero": True
            }]
        }
        skl = skeleton([
            {"index": 0, "name": "root", "parent_index": -1, "raw_float_payload_12": [1.0] * 12},
            {"index": 1, "name": "head", "parent_index": 0, "raw_float_payload_12": [1.0] * 12},
            {"index": 2, "name": "eye", "parent_index": 1, "raw_float_payload_12": [1.0] * 12},
        ])
        result = analyze_hierarchy(model, skl)
        self.assertTrue(result["all_active_weight_bones_present_in_body_skl"])
        self.assertTrue(result["all_model_palette_bones_present_in_body_skl"])
        self.assertTrue(result["all_model_palette_parent_ancestors_present"])
        self.assertEqual(result["model_palette_parent_chain_ancestors_missing"], [])
        self.assertFalse(result["gates"]["render_parent_equivalence_verified"])

    def test_face_matrix_matches_inverse_body_skl_transform(self):
        # Body transform is a proper 90-degree Z rotation plus translation.
        body = [
            0.0, -1.0, 0.0, 1.0,
            1.0, 0.0, 0.0, 2.0,
            0.0, 0.0, 1.0, 3.0,
        ]
        face_inverse = [
            0.0, 1.0, 0.0, -2.0,
            -1.0, 0.0, 0.0, 1.0,
            0.0, 0.0, 1.0, -3.0,
        ]
        result = compare_model_to_inverse_body_skl(
            [{"bone_name": "sk_head", "values": face_inverse}],
            [{"index": 0, "name": "sk_head", "parent_index": -1,
              "raw_float_payload_12": body}],
        )
        self.assertEqual(result["compared_bone_count"], 1)
        self.assertEqual(result["inverse_candidate_match_count"], 1)
        self.assertTrue(result["all_compared_bones_within_tolerance"])
        row = result["per_bone"][0]
        self.assertEqual(row["body_skl_parent"], None)
        self.assertEqual(row["max_absolute_difference_face_vs_inverse_body_skl"], 0.0)
        self.assertEqual(row["face_times_body_identity_residual"], 0.0)
        self.assertEqual(row["body_times_face_identity_residual"], 0.0)

    def test_analyze_hierarchy_separates_raw_and_inverse_matrix_crosswalks(self):
        body = [
            0.0, -1.0, 0.0, 1.0,
            1.0, 0.0, 0.0, 2.0,
            0.0, 0.0, 1.0, 3.0,
        ]
        face_inverse = [
            0.0, 1.0, 0.0, -2.0,
            -1.0, 0.0, 0.0, 1.0,
            0.0, 0.0, 1.0, -3.0,
        ]
        model = {
            "validated": True, "model_version": 19,
            "bone_names": ["sk_head"], "bone_matrix_count": 1,
            "bone_matrices_in_file_order": [
                {"bone_name": "sk_head", "values": face_inverse}
            ],
            "geometry_count": 0, "mesh_count": 0,
            "geometries": [], "meshes": [],
        }
        body_skl = skeleton([
            {"index": 0, "name": "sk_head", "parent_index": -1,
             "raw_float_payload_12": body},
        ])
        result = analyze_hierarchy(model, body_skl)
        self.assertIn("model_vs_body_skl_raw_matrix_crosswalk", result)
        self.assertIn("model_vs_inverse_body_skl_matrix_crosswalk", result)
        self.assertEqual(
            result["model_vs_body_skl_raw_matrix_crosswalk"]["exact_numeric_match_count"],
            0,
        )
        self.assertEqual(
            result["model_vs_inverse_body_skl_matrix_crosswalk"]["inverse_candidate_match_count"],
            1,
        )
        self.assertTrue(
            result["gates"]["inverse_body_skl_reference_transform_correspondence_candidate_verified"]
        )

    def test_inverse_body_skl_comparison_rejects_non_orthonormal_basis(self):
        body = [
            2.0, 0.0, 0.0, 1.0,
            0.0, 1.0, 0.0, 2.0,
            0.0, 0.0, 1.0, 3.0,
        ]
        result = compare_model_to_inverse_body_skl(
            [{"bone_name": "sk_head", "values": body}],
            [{"index": 0, "name": "sk_head", "parent_index": -1,
              "raw_float_payload_12": body}],
        )
        self.assertEqual(result["compared_bone_count"], 0)
        self.assertEqual(result["unsupported_bone_count"], 1)
        self.assertFalse(result["all_compared_bones_within_tolerance"])
        self.assertIn("proper orthonormal", result["per_bone"][0]["reason"])

    def test_model_palette_file_order_and_indices_are_preserved(self):
        model = {
            "validated": True, "model_version": 19,
            "bone_names": ["skf_jaw", "sk_head", "skf_brow_o_l"],
            "bone_matrix_count": 3,
            "geometry_count": 0, "mesh_count": 0,
            "bone_matrices_in_file_order": [
                {"bone_name": "skf_jaw", "values": [1.0] * 12},
                {"bone_name": "sk_head", "values": [1.0] * 12},
                {"bone_name": "skf_brow_o_l", "values": [1.0] * 12},
            ],
            "geometries": [], "meshes": []
        }
        skl = skeleton([
            {"index": 0, "name": "sk_head", "parent_index": -1, "raw_float_payload_12": [1.0] * 12},
        ])
        result = analyze_hierarchy(model, skl)
        self.assertEqual(result["model_palette_bones_in_file_order"], [
            {"model_palette_index": 0, "name": "skf_jaw"},
            {"model_palette_index": 1, "name": "sk_head"},
            {"model_palette_index": 2, "name": "skf_brow_o_l"},
        ])

    def test_reports_ancestor_outside_model_palette(self):
        model = {
            "validated": True,
            "model_version": 19,
            "bone_names": ["head", "eye"],
            "bone_matrix_count": 2,
            "geometry_count": 1,
            "mesh_count": 1,
            "bone_matrices_in_file_order": [
                {"bone_name": "head", "values": [1.0] * 12},
                {"bone_name": "eye", "values": [1.0] * 12},
            ],
            "geometries": [{
                "vertex_count": 10, "triangle_count": 8,
                "skinning_present": True, "weight_sum_min": 1.0, "weight_sum_max": 1.0,
                "active_bone_index_histograms": [{
                    "active_local_to_global_bone_counts": {"0:1:head": 10, "1:2:eye": 2}
                }]
            }],
            "meshes": []
        }
        skl = skeleton([
            {"index": 0, "name": "root", "parent_index": -1, "raw_float_payload_12": [1.0] * 12},
            {"index": 1, "name": "head", "parent_index": 0, "raw_float_payload_12": [1.0] * 12},
            {"index": 2, "name": "eye", "parent_index": 1, "raw_float_payload_12": [1.0] * 12},
        ])
        result = analyze_hierarchy(model, skl)
        self.assertFalse(result["all_model_palette_parent_ancestors_present"])
        self.assertEqual(result["model_palette_parent_chain_ancestors_missing"], [
            {"bone": "eye", "missing_palette_ancestors": ["root"]},
            {"bone": "head", "missing_palette_ancestors": ["root"]}
        ])

    def test_reports_active_bone_missing_from_body_skl(self):
        model = {
            "validated": True, "model_version": 19,
            "bone_names": ["face_helper"], "bone_matrix_count": 1,
            "geometry_count": 1, "mesh_count": 1,
            "bone_matrices_in_file_order": [
                {"bone_name": "face_helper", "values": [1.0] * 12}
            ],
            "geometries": [{
                "vertex_count": 4, "triangle_count": 2,
                "skinning_present": True, "weight_sum_min": 1.0, "weight_sum_max": 1.0,
                "active_bone_index_histograms": [{
                    "active_local_to_global_bone_counts": {"0:0:face_helper": 4}
                }]
            }],
            "meshes": []
        }
        skl = skeleton([
            {"index": 0, "name": "root", "parent_index": -1, "raw_float_payload_12": [1.0] * 12},
        ])
        result = analyze_hierarchy(model, skl)
        self.assertEqual(result["model_palette_bones_missing_from_body_skl"], ["face_helper"])
        self.assertEqual(result["active_weight_bones_missing_from_body_skl"], ["face_helper"])

    def test_incomplete_weight_descriptor_is_explicitly_unresolved(self):
        model = {
            "validated": True, "model_version": 19,
            "bone_names": ["sk_chest"], "bone_matrix_count": 1,
            "geometry_count": 1, "mesh_count": 1,
            "bone_matrices_in_file_order": [
                {"bone_name": "sk_chest", "values": [1.0] * 12}
            ],
            "geometries": [{
                "vertex_count": 4, "triangle_count": 2,
                "skinning_present": False,
                "skinning_descriptor_status": "bone_indices_without_weights",
                "weight_sum_min": None, "weight_sum_max": None,
                "active_bone_index_histograms": []
            }],
            "meshes": []
        }
        skl = skeleton([
            {"index": 0, "name": "root", "parent_index": -1, "raw_float_payload_12": [1.0] * 12},
            {"index": 1, "name": "sk_chest", "parent_index": 0, "raw_float_payload_12": [1.0] * 12},
        ])
        result = analyze_hierarchy(model, skl)
        self.assertFalse(result["all_skinning_descriptors_resolved"])
        self.assertEqual(result["unresolved_skinning_geometries"], [
            {"geometry_index": 0, "descriptor_status": "bone_indices_without_weights"}
        ])
        self.assertFalse(result["gates"]["all_skinning_descriptors_resolved"])

    def test_keeps_renderer_animation_and_production_gates_closed(self):
        model = {
            "validated": True, "model_version": 19,
            "bone_names": ["root"], "bone_matrix_count": 1,
            "geometry_count": 0, "mesh_count": 0,
            "bone_matrices_in_file_order": [
                {"bone_name": "root", "values": [1.0] * 12}
            ], "geometries": [], "meshes": []
        }
        skl = skeleton([
            {"index": 0, "name": "root", "parent_index": -1, "raw_float_payload_12": [1.0] * 12},
        ])
        result = analyze_hierarchy(model, skl)
        self.assertFalse(result["gates"]["render_parent_equivalence_verified"])
        self.assertFalse(result["gates"]["helper_bone_semantics_verified"])
        self.assertFalse(result["gates"]["animation_tracks_mapped"])
        self.assertFalse(result["gates"]["production_asset_approved"])

    def test_rejects_duplicate_model_palette_names(self):
        model = {"validated": True, "bone_names": ["head", "head"], "bone_matrix_count": 2,
                 "bone_matrices_in_file_order": [], "geometries": [], "meshes": []}
        skl = skeleton([{"index": 0, "name": "head", "parent_index": -1}])
        with self.assertRaisesRegex(ValueError, "duplicate bone names"):
            analyze_hierarchy(model, skl)

    def test_rejects_body_skeleton_duplicate_indices_and_parent_cycles(self):
        model = {"validated": True, "bone_names": ["head"], "bone_matrix_count": 1,
                 "bone_matrices_in_file_order": [{}], "geometries": [], "meshes": []}
        duplicate = skeleton([
            {"index": 0, "name": "head", "parent_index": -1},
            {"index": 0, "name": "other", "parent_index": -1},
        ])
        with self.assertRaisesRegex(ValueError, "contiguous zero-based"):
            analyze_hierarchy(model, duplicate)
        cycle = skeleton([
            {"index": 0, "name": "head", "parent_index": 1},
            {"index": 1, "name": "other", "parent_index": 0},
        ])
        with self.assertRaisesRegex(ValueError, "parent cycle"):
            analyze_hierarchy(model, cycle)

    def test_rejects_active_weight_names_outside_model_palette(self):
        model = {"validated": True, "bone_names": ["head"], "bone_matrix_count": 1,
                 "bone_matrices_in_file_order": [{}], "geometries": [{
                     "active_bone_index_histograms": [{
                         "active_local_to_global_bone_counts": {"0:0:other": 1}
                     }]
                 }], "meshes": []}
        skl = skeleton([{"index": 0, "name": "head", "parent_index": -1}])
        with self.assertRaisesRegex(ValueError, "absent from the MODEL palette"):
            analyze_hierarchy(model, skl)


if __name__ == "__main__":
    unittest.main()
