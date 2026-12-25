import json
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.cpk_model_asset_census import compare_inverse_skl_payloads
from tools.pes_model.pes18_dt36_face_body_skl_crosswalk import (
    EXPECTED_DT36_SHA256,
    FaceBodySklCrosswalkError,
    build_crosswalk,
)


def model_row(path, status, structural=None):
    row = {
        "parent_cpk_path": "common/character0/model/character/face/real/100117.cpk",
        "path": path,
        "status": status,
    }
    if structural is not None:
        row["structural_summary"] = structural
    return row


def structural_summary(bones, active, groups, matrix_records=None):
    return {
        "validated": True,
        "model_version": 19,
        "bone_names": bones,
        "active_weight_bone_names": active,
        "body_anchor_matrix_records": matrix_records or [],
        "meshes": [{"bone_group_names": groups}],
        "skin_complete_geometry_count": 1,
        "skin_unresolved_geometry_count": 0,
    }


class FaceBodySklCrosswalkTests(unittest.TestCase):
    def test_inverse_matrix_comparison_prefers_raw_float32_and_reports_components(self):
        rounded = [
            1.0, 0.0, 0.0, 0.0,
            0.0, 1.0, 0.0, 0.0,
            0.0, 0.0, 1.0, 0.0,
        ]
        raw = list(rounded)
        raw[0] = 1.0000001192092896
        result = compare_inverse_skl_payloads(
            [{
                "bone_name": "sk_head",
                "values": rounded,
                "raw_float32_values": raw,
            }],
            [{
                "name": "sk_head",
                "raw_float_payload_12": rounded,
            }],
        )
        row = result["per_bone"][0]
        self.assertEqual(row["model_matrix_value_source"], "raw_float32_values")
        self.assertEqual(row["max_absolute_difference_component_indices"], [0])
        self.assertEqual(row["max_absolute_difference_component_labels"], ["row_1_col_1"])
        self.assertAlmostEqual(
            row["component_signed_differences"][0],
            1.1920928955078125e-7,
            delta=1e-12,
        )
        self.assertFalse(row["matches_exactly"])

    def _fixture(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        root = Path(temp.name)
        structural = {
            "source": {
                "file": "dt36_x36.cpk",
                "size_bytes": 1720875070,
                "sha256": EXPECTED_DT36_SHA256,
                "sha256_verification": "verified_by_workflow_source_pin",
                "model_candidate_count": 3,
            },
            "models": [
                model_row(
                    "common/character0/model/character/face/real/100117/face_high_x360.model",
                    "model_v19_structurally_validated",
                    structural_summary(
                        ["sk_chest", "sk_neck", "sk_head"],
                        ["sk_head", "sk_neck"],
                        ["sk_chest", "sk_neck", "sk_head"],
                        [
                            {
                                "bone_name": "sk_head",
                                "values": [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0],
                            },
                            {
                                "bone_name": "sk_neck",
                                "values": [1.00005, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0],
                            },
                        ],
                    ),
                ),
                model_row(
                    "common/character0/model/character/face/real/100117/hair_high_x360.model",
                    "model_v19_geometry_validated_skinning_incomplete",
                    structural_summary(["dsk_hair", "sk_head"], ["sk_head"], ["dsk_hair", "sk_head"]),
                ),
                model_row(
                    "common/character0/model/character/face/real/100117/hair_d_x360.model",
                    "model_v19_structurally_validated",
                    structural_summary(
                        ["sk_head", "bone_not_in_body_skl"],
                        ["bone_not_in_body_skl"],
                        ["sk_head", "bone_not_in_body_skl"],
                    ),
                ),
                model_row(
                    "common/character0/model/character/face/real/100117/blocked.model",
                    "model_v19_structure_rejected",
                ),
            ],
        }
        skl = {
            "source_file": "body.skl.wesys",
            "source_sha256": "body-wrapper-sha",
            "decoded_sha256": "body-decoded-sha",
            "header": {"bone_count": 5},
            "validation": {
                "record_count_matches_header": True,
                "bone_names_unique": True,
                "parent_chains_acyclic": True,
                "root_count": 1,
            },
            "records": [
                {"index": 0, "name": "root", "parent_index": -1},
                {"index": 1, "name": "sk_chest", "parent_index": 0, "raw_float_payload_12": [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0]},
                {"index": 2, "name": "sk_neck", "parent_index": 1, "raw_float_payload_12": [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0]},
                {"index": 3, "name": "sk_head", "parent_index": 1, "raw_float_payload_12": [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0]},
                {"index": 4, "name": "dsk_hair", "parent_index": 3, "raw_float_payload_12": [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0]},
            ],
        }
        census_path = root / "census.json"
        skl_path = root / "body-skl.json"
        output_path = root / "crosswalk.json"
        census_path.write_text(json.dumps(structural))
        skl_path.write_text(json.dumps(skl))
        return census_path, skl_path, output_path

    def test_crosswalks_all_validated_palette_names_and_keeps_parent_gate_separate(self):
        census, skl, output = self._fixture()
        result = build_crosswalk(census, skl, output)
        models = result["models"]
        face = next(x for x in models if x["path"].endswith("face_high_x360.model"))
        self.assertEqual(face["status"], "all_model_bone_names_present_in_body_skl")
        self.assertTrue(face["all_palette_bones_present_in_body_skl"])
        matrix = face["body_anchor_matrix_comparison"]
        self.assertEqual(matrix["compared_bone_count"], 2)
        self.assertEqual(matrix["exact_numeric_match_count"], 1)
        self.assertEqual(matrix["tolerance_match_counts"], {"1e-05": 1, "1e-04": 2, "1e-03": 2})
        self.assertEqual(
            result["summary"]["body_anchor_matrix_comparison_bone_frequency"],
            {"sk_head": 1, "sk_neck": 1},
        )
        self.assertFalse(face["all_palette_parent_ancestors_in_model_palette"])
        self.assertEqual(
            result["summary"]["models_with_all_palette_parent_ancestors_in_palette_count"], 0
        )
        self.assertEqual(
            face["missing_palette_parent_ancestors"],
            [
                {"bone": "sk_chest", "missing_palette_ancestors": ["root"]},
                {"bone": "sk_head", "missing_palette_ancestors": ["root"]},
                {"bone": "sk_neck", "missing_palette_ancestors": ["root"]},
            ],
        )
        hair = next(x for x in models if x["path"].endswith("hair_high_x360.model"))
        self.assertEqual(hair["status"], "all_model_bone_names_present_in_body_skl")
        self.assertEqual(hair["model_validation_status"], "model_v19_geometry_validated_skinning_incomplete")
        self.assertEqual(
            result["summary"]["all_model_bone_names_present_in_body_skl_count"], 2
        )
        self.assertEqual(
            result["summary"]["no_validated_model_palette_count"], 1
        )
        self.assertFalse(result["summary"]["production_asset_approved"])
        saved = json.loads(output.read_text())
        self.assertEqual(saved["body_skl"]["bone_count"], 5)

    def test_reports_missing_palette_active_and_group_bones(self):
        census, skl, output = self._fixture()
        result = build_crosswalk(census, skl, output)
        missing = next(x for x in result["models"] if x["path"].endswith("hair_d_x360.model"))
        self.assertEqual(missing["status"], "missing_model_bone_names_in_body_skl")
        self.assertEqual(missing["missing_palette_bones"], ["bone_not_in_body_skl"])
        self.assertEqual(missing["missing_active_weight_bones"], ["bone_not_in_body_skl"])
        self.assertEqual(missing["missing_mesh_bone_group_names"], ["bone_not_in_body_skl"])

    def test_rejects_unpinned_dt36_structural_report(self):
        census, skl, output = self._fixture()
        data = json.loads(census.read_text())
        data["source"]["sha256"] = "not-pinned"
        census.write_text(json.dumps(data))
        with self.assertRaisesRegex(FaceBodySklCrosswalkError, "not from the pinned source"):
            build_crosswalk(census, skl, output)

    def test_rejects_unvalidated_body_skl_parent_graph(self):
        census, skl, output = self._fixture()
        data = json.loads(skl.read_text())
        data["validation"]["parent_chains_acyclic"] = False
        skl.write_text(json.dumps(data))
        with self.assertRaisesRegex(FaceBodySklCrosswalkError, "not verified acyclic"):
            build_crosswalk(census, skl, output)


if __name__ == "__main__":
    unittest.main()
