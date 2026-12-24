import json
import struct
import zlib
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.cpk_model_asset_census import (
    CensusError,
    census_cpk,
    classify_asset_path,
    companion_asset_detail,
    core_rig_evidence,
    compare_bone_payloads,
    select_body_skeleton,
    CORE_RIG_BONES,
    select_model_entries,
)


class CoreRigEvidenceTests(unittest.TestCase):
    def test_reports_full_body_rig_candidate_only_from_broad_active_core_weights(self):
        names = set(CORE_RIG_BONES) | {"dsk_hip", "dsk_clavicle_l", "dsk_clavicle_r"}
        result = core_rig_evidence(names, set(CORE_RIG_BONES), names, "character_unclassified")
        self.assertTrue(result["full_body_rig_coverage_candidate"])
        self.assertEqual(result["body_skl_exact_name_overlap_count"], len(names))
        self.assertEqual(result["body_skl_missing_bone_names"], [])
        self.assertEqual(result["body_core_rig_coverage"]["active_weighted_core_bones"], 18)

    def test_face_path_is_not_promoted_even_with_shared_chest_and_neck_names(self):
        names = set(CORE_RIG_BONES)
        result = core_rig_evidence(names, names, names, "face")
        self.assertFalse(result["full_body_rig_coverage_candidate"])

    def test_limb_only_palette_does_not_become_full_body_candidate(self):
        names = {"sk_upperarm_l", "sk_forearm_l", "sk_hand_l", "sk_upperarm_r", "sk_forearm_r", "sk_hand_r"}
        result = core_rig_evidence(names, names, names, "body_or_limb")
        self.assertFalse(result["full_body_rig_coverage_candidate"])

class BonePayloadComparisonTests(unittest.TestCase):
    def test_detects_exact_and_tolerant_same_name_payload_correspondence(self):
        model = [
            {"bone_name": "sk_chest", "values": [1.0] * 12},
            {"bone_name": "sk_neck", "values": [1.000001] * 12},
            {"bone_name": "sk_head", "values": [2.0] * 12},
        ]
        skl = [
            {"name": "sk_chest", "raw_float_payload_12": [1.0] * 12},
            {"name": "sk_neck", "raw_float_payload_12": [1.0] * 12},
            {"name": "sk_head", "raw_float_payload_12": [3.0] * 12},
        ]
        report = compare_bone_payloads(model, skl, include_values=True)
        self.assertEqual(report["compared_bone_count"], 3)
        self.assertEqual(report["per_bone"][0]["model_raw_float_payload_12"], [1.0] * 12)
        self.assertEqual(report["per_bone"][0]["skeleton_raw_float_payload_12"], [1.0] * 12)
        self.assertEqual(report["exact_numeric_match_count"], 1)
        self.assertEqual(report["within_tolerance_match_count"], 2)
        self.assertAlmostEqual(report["max_absolute_difference"], 1.0)
        self.assertIn("does not identify matrix layout", report["interpretation"])

    def test_ignores_unmatched_names_and_malformed_float_payloads(self):
        report = compare_bone_payloads(
            [{"bone_name": "sk_chest", "values": [1.0] * 11}, {"bone_name": "unknown", "values": [1.0] * 12}],
            [{"name": "sk_chest", "raw_float_payload_12": [1.0] * 12}],
        )
        self.assertEqual(report["compared_bone_count"], 0)



class BodySkeletonSelectionTests(unittest.TestCase):
    def test_selects_only_one_canonical_body_skl(self):
        rows = [
            {"path": "common/character/body/body.skl", "skeleton": {"bone_names": ["sk_chest"], "hierarchy": [{"name": "sk_chest"}]}},
            {"path": "common/character/face/face.skl", "skeleton": {"bone_names": ["sk_head"], "hierarchy": [{"name": "sk_head"}]}},
        ]
        selected = select_body_skeleton(rows)
        self.assertEqual(selected["status"], "selected_unique_canonical_body_skl")
        self.assertEqual(selected["selected_path"], "common/character/body/body.skl")
        self.assertEqual(selected["skeleton"]["bone_names"], ["sk_chest"])

    def test_refuses_to_merge_multiple_canonical_body_skeletons(self):
        rows = [
            {"path": "common/a/body/body.skl", "skeleton": {"bone_names": ["sk_a"]}},
            {"path": "common/b/body/body.skl", "skeleton": {"bone_names": ["sk_b"]}},
        ]
        selected = select_body_skeleton(rows)
        self.assertEqual(selected["status"], "body_skl_reference_ambiguous")
        self.assertIsNone(selected["skeleton"])
        self.assertIsNone(selected["selected_path"])

    def test_does_not_promote_an_unrelated_single_skeleton(self):
        rows = [
            {"path": "common/character/face/face.skl", "skeleton": {"bone_names": ["sk_head"]}},
        ]
        selected = select_body_skeleton(rows)
        self.assertEqual(selected["status"], "body_skl_reference_not_found")
        self.assertIsNone(selected["skeleton"])

    def test_explicit_skeleton_path_is_exact_and_fail_closed(self):
        rows = [
            {"path": "common/character/body/body.skl", "skeleton": {"bone_names": ["sk_chest"]}},
            {"path": "common/character/face/face.skl", "skeleton": {"bone_names": ["sk_head"]}},
        ]
        selected = select_body_skeleton(rows, "common/character/face/face.skl")
        self.assertEqual(selected["status"], "selected_explicit_path")
        self.assertEqual(selected["selected_path"], "common/character/face/face.skl")
        missing = select_body_skeleton(rows, "common/other/body.skl")
        self.assertEqual(missing["status"], "requested_body_skl_not_found")
        self.assertIsNone(missing["skeleton"])


class ModelEntrySelectionTests(unittest.TestCase):
    def test_selects_model_files_without_requiring_body_or_torso_names(self):
        rows = [
            {"path": "common/character/player/0001/model/face_high.model"},
            {"path": "common/character/player/0001/model/player_core.model"},
            {"path": "common/character/body/arm.fmdl"},
            {"path": "common/character/body/body.skl"},
            {"path": "common/stadium/model/stadium.model"},
            {"path": "common/character/body/body.mtl"},
            {"path": "common/character/body/skin.dds"},
        ]
        selected = select_model_entries(rows)
        self.assertEqual(
            [path.as_posix() for path, _row in selected],
            [
                "common/character/body/arm.fmdl",
                "common/character/body/body.skl",
                "common/character/player/0001/model/face_high.model",
                "common/character/player/0001/model/player_core.model",
                "common/stadium/model/stadium.model",
            ],
        )

    def test_rejects_unsafe_paths(self):
        with self.assertRaises(CensusError):
            select_model_entries([{"path": "../outside/torso.model"}])

    def test_path_classification_does_not_promote_generic_character_to_body(self):
        self.assertEqual(
            classify_asset_path("common/character/player/0001/model/player_core.model"),
            "character_unclassified",
        )
        self.assertEqual(
            classify_asset_path("common/character/player/0001/model/face_high.model"),
            "face",
        )
        self.assertEqual(
            classify_asset_path("common/stadium/model/field.model"),
            "environment",
        )


class CompanionAssetInspectionTests(unittest.TestCase):
    def test_validates_same_directory_material_xml_text(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "source.cpk"
            payload = b"<material><texture>playersuit_bsm.dds</texture></material>"
            data = bytearray(b"\x00" * 320)
            data[136:136 + len(payload)] = payload
            cpk.write_bytes(data)
            entry = {"path": "common/character/playersuit/playersuit.xml", "file_size": len(payload), "extract_size": len(payload), "file_offset": 8}
            with cpk.open("rb") as source:
                result = companion_asset_detail(source, entry, {"ContentOffset": 128, "TocOffset": 240}, len(data))
            self.assertEqual(result["status"], "text_preview_validated")
            self.assertIn("playersuit_bsm.dds", result["text_preview"])

    def test_validates_standard_dds_header_and_mip_metadata(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "source.cpk"
            payload = bytearray(128)
            payload[0:4] = b"DDS "
            struct.pack_into("<I", payload, 4, 124)
            struct.pack_into("<I", payload, 12, 512)
            struct.pack_into("<I", payload, 16, 1024)
            struct.pack_into("<I", payload, 28, 10)
            struct.pack_into("<I", payload, 80, 4)
            payload[84:88] = b"DXT5"
            data = bytearray(b"\x00" * 320)
            data[136:264] = payload
            cpk.write_bytes(data)
            entry = {"path": "common/character/playersuit_bsm.dds", "file_size": 128, "extract_size": 128, "file_offset": 8}
            with cpk.open("rb") as source:
                result = companion_asset_detail(source, entry, {"ContentOffset": 128, "TocOffset": 240}, len(data))
            self.assertEqual(result["status"], "dds_header_validated")
            self.assertEqual(result["dds"]["width"], 1024)
            self.assertEqual(result["dds"]["height"], 512)
            self.assertEqual(result["dds"]["mipmap_count"], 10)
            self.assertEqual(result["dds"]["fourcc"], "DXT5")

class BoundedModelCensusTests(unittest.TestCase):
    def test_reads_exact_toc_offset_and_reports_non_model_signature(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "source.cpk"
            data = bytearray(b"\x00" * 320)
            data[136:144] = b"PLAIN!!!"
            cpk.write_bytes(data)
            report = {
                "size_bytes": len(data),
                "header_values": {"ContentOffset": 128, "TocOffset": 240},
                "directory_entries": [
                    {
                        "path": "common/character/player/1/model/player_core.model",
                        "file_size": 8,
                        "extract_size": 8,
                        "file_offset": 8,
                    }
                ],
            }
            result = census_cpk(cpk, report)
            row = result["entries"][0]
            self.assertEqual(row["absolute_offset"], 136)
            self.assertEqual(row["status"], "model_signature_not_found")
            self.assertEqual(result["model_asset_candidate_count"], 1)
            self.assertEqual(result["model_v19_structurally_validated_count"], 0)

    def test_compressed_non_crilayla_payload_is_rejected_not_promoted(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "source.cpk"
            data = bytearray(b"\x00" * 320)
            data[136:144] = b"PACKED!!"
            cpk.write_bytes(data)
            report = {
                "size_bytes": len(data),
                "header_values": {"ContentOffset": 128, "TocOffset": 240},
                "directory_entries": [
                    {
                        "path": "common/character/body/torso.model",
                        "file_size": 8,
                        "extract_size": 16,
                        "file_offset": 8,
                    }
                ],
            }
            result = census_cpk(cpk, report)
            self.assertEqual(result["entries"][0]["status"], "candidate_rejected")
            self.assertIn("not CRILAYLA", result["entries"][0]["error"])

    def test_total_read_budget_stops_before_next_candidate(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "source.cpk"
            cpk.write_bytes(b"\x00" * 512)
            report = {
                "size_bytes": 512,
                "header_values": {"ContentOffset": 128, "TocOffset": 480},
                "directory_entries": [
                    {
                        "path": "common/character/body/arm.model",
                        "file_size": 8,
                        "extract_size": 8,
                        "file_offset": 8,
                    },
                    {
                        "path": "common/character/body/leg.model",
                        "file_size": 8,
                        "extract_size": 8,
                        "file_offset": 24,
                    },
                ],
            }
            result = census_cpk(cpk, report, max_total_bytes=8)
            statuses = [row["status"] for row in result["entries"]]
            self.assertEqual(statuses[0], "model_signature_not_found")
            self.assertEqual(statuses[1], "total_read_budget_reached")
            self.assertEqual(result["candidates_read_bytes"], 8)


    def test_decoded_output_budget_stops_before_wesys_expansion(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "source.cpk"
            plain = b"decoded-wesys-payload"
            compressed = zlib.compress(plain)
            payload = (
                b"\\x01\\x10\\x81WESYS"
                + len(compressed).to_bytes(4, "big")
                + len(plain).to_bytes(4, "big")
                + compressed
            )
            data = bytearray(b"\\x00" * 512)
            data[136:136 + len(payload)] = payload
            cpk.write_bytes(data)
            report = {
                "size_bytes": len(data),
                "header_values": {"ContentOffset": 128, "TocOffset": 480},
                "directory_entries": [
                    {
                        "path": "common/character/body/arm.model",
                        "file_size": len(payload),
                        "extract_size": len(payload),
                        "file_offset": 8,
                    },
                ],
            }
            result = census_cpk(cpk, report, max_total_decoded_bytes=len(plain) - 1)
            self.assertEqual(result["entries"][0]["status"], "decoded_output_budget_reached")
            self.assertEqual(result["entries"][0]["advertised_decoded_size"], len(plain))
            self.assertEqual(result["candidate_decoded_output_bytes"], 0)
            self.assertEqual(result["candidates_read_bytes"], len(payload))

    def test_rejects_non_list_directory_entries_and_non_integer_limits(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "source.cpk"
            cpk.write_bytes(b"\\x00" * 320)
            report = {
                "size_bytes": 320,
                "header_values": {"ContentOffset": 128, "TocOffset": 240},
                "directory_entries": {},
            }
            with self.assertRaises(CensusError):
                census_cpk(cpk, report)
            report["directory_entries"] = []
            with self.assertRaises(CensusError):
                census_cpk(cpk, report, max_total_decoded_bytes=True)

    def test_rejects_invalid_cpk_boundaries(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "source.cpk"
            cpk.write_bytes(b"\x00" * 320)
            report = {
                "size_bytes": 320,
                "header_values": {"ContentOffset": 512, "TocOffset": 128},
                "directory_entries": [],
            }
            with self.assertRaises(CensusError):
                census_cpk(cpk, report)


if __name__ == "__main__":
    unittest.main()
