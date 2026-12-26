import hashlib
import pathlib
import struct
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from pes18_common_face_model_crosscheck import (
    compare_common_model, compare_external_candidate_reference_position,
    collect_external_eye_reference_comparisons, decode_model_blob,
)


def identity_3x4():
    return [
        1.0, 0.0, 0.0, 0.0,
        0.0, 1.0, 0.0, 0.0,
        0.0, 0.0, 1.0, 0.0,
    ]


def make_model(names):
    payload = bytearray(0x300)
    payload[:8] = b"MODEL\0\0\0"
    struct.pack_into(">I", payload, 8, 0x10)
    struct.pack_into(">I", payload, 12, 19)
    root = 0x18
    struct.pack_into(">3I", payload, root, 12, 11, 4)
    pointers = [0x38, 0, 0, 0, 0x58, 0x128, 0, 0, 0, 0, 0]
    struct.pack_into(">11I", payload, root + 12, *pointers)

    section0 = 0x50
    struct.pack_into(">3I", payload, section0, 12, 2, 4)
    struct.pack_into(">2I", payload, section0 + 12, 0x40, 0)
    matrix_array = 0x90
    struct.pack_into(">3I", payload, matrix_array, 16, len(names), 12)
    records = matrix_array + 16
    matrix_data = records + len(names) * 12
    for index, _name in enumerate(names):
        relative = matrix_data + index * 48 - matrix_array
        struct.pack_into(">3I", payload, records + index * 12, relative, 7, 1)
        struct.pack_into(">12f", payload, matrix_array + relative, *identity_3x4())

    section5 = 0x140
    struct.pack_into(">3I", payload, section5, 12, len(names), 4)
    name_records = section5 + 12
    name_start = section5 + 0x40
    for index, name in enumerate(names):
        encoded = name.encode("ascii") + b"\0"
        relative = 0x40 + index * 0x20
        struct.pack_into(">I", payload, name_records + index * 4, relative)
        start = name_start + index * 0x20
        payload[start:start + len(encoded)] = encoded
    return bytes(payload)


class CommonFaceModelCrosscheckTests(unittest.TestCase):
    def test_decodes_raw_model_blob_without_wesys_wrapper(self):
        payload = make_model(["sk_head"])
        self.assertEqual(decode_model_blob(payload), payload)

    def test_common_eye_inverse_translation_supports_external_candidate_point(self):
        values = [
            1.0, 0.0, 0.0, -1.0,
            0.0, 1.0, 0.0, -2.0,
            0.0, 0.0, 1.0, -3.0,
        ]
        result = compare_external_candidate_reference_position(
            values,
            {
                "reference_position": [1.0, 2.0, 3.0],
                "transform_status": "external candidate only; translation reference",
            },
        )
        self.assertIsNotNone(result)
        self.assertEqual(result["status"], "candidate_reference_position_compared")
        self.assertEqual(result["inverse_matrix_translation"], [1.0, 2.0, 3.0])
        self.assertEqual(result["inverse_translation_distance"], 0.0)
        self.assertGreater(result["raw_fourth_column_distance"], 1.0)
        self.assertTrue(result["inverse_translation_closer_than_raw_fourth_column"])

    def test_eye_reference_crosscheck_rejects_nonorthonormal_matrix(self):
        values = [
            2.0, 0.0, 0.0, -1.0,
            0.0, 1.0, 0.0, -2.0,
            0.0, 0.0, 1.0, -3.0,
        ]
        result = compare_external_candidate_reference_position(
            values, {"reference_position": [1.0, 2.0, 3.0]}
        )
        self.assertEqual(result["status"], "unsupported_non_orthonormal_common_matrix")
        self.assertFalse(result["matrix_basis"]["proper_orthonormal_basis"])

    def test_aggregates_eye_reference_rows_across_duplicate_common_assets(self):
        models = [
            {"path": "eye.model", "per_bone": [
                {"bone_name": "skf_eye_l",
                 "external_candidate_reference_position_crosscheck": {
                     "inverse_translation_closer_than_raw_fourth_column": True}},
                {"bone_name": "skf_eye_r",
                 "external_candidate_reference_position_crosscheck": {
                     "inverse_translation_closer_than_raw_fourth_column": True}},
            ]},
            {"path": "eye_new.model", "per_bone": [
                {"bone_name": "skf_eye_l",
                 "external_candidate_reference_position_crosscheck": {
                     "inverse_translation_closer_than_raw_fourth_column": True}},
                {"bone_name": "skf_eye_r",
                 "external_candidate_reference_position_crosscheck": {
                     "inverse_translation_closer_than_raw_fourth_column": True}},
            ]},
        ]
        rows = collect_external_eye_reference_comparisons(models)
        self.assertEqual(len(rows), 4)
        self.assertEqual(
            {row["model_path"] for row in rows}, {"eye.model", "eye_new.model"}
        )
        self.assertTrue(all(row["inverse_translation_closer_than_raw_fourth_column"]
                            for row in rows))

    def test_common_helper_palette_is_reported_without_assigning_parent(self):
        payload = make_model(["sk_head", "skf_eye_l"])
        with tempfile.TemporaryDirectory() as directory:
            path = pathlib.Path(directory) / "eye.model"
            path.write_bytes(payload)
            report = compare_common_model(
                path,
                {"path": "common/face/eye.model",
                 "decoded_sha256": hashlib.sha256(payload).hexdigest()},
                ["sk_head"],
                {"sk_head": tuple(identity_3x4())},
                {"sk_head": {
                    "index": 0, "parent_index": -1,
                    "raw_float_payload_12": identity_3x4(),
                }},
                {"sk_head": {"render_parent": None},
                 "skf_eye_l": {"render_parent": "skf_glabella"}},
            )
        self.assertEqual(report["palette_count"], 2)
        self.assertEqual(report["player100117_shared_name_count"], 1)
        self.assertIn("skf_eye_l", report["helper_target_matrix_names"])
        helper = next(row for row in report["per_bone"] if row["bone_name"] == "skf_eye_l")
        self.assertEqual(helper["external_candidate_render_parent_for_name"], "skf_glabella")
        self.assertNotIn("render_parent", helper)
        self.assertEqual(report["common_to_inverse_body_pairs"], 1)
        self.assertEqual(report["common_to_inverse_body_pairs_within_5e_5"], 1)


if __name__ == "__main__":
    unittest.main()
