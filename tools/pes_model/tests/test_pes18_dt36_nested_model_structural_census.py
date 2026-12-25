import json
import struct
import tempfile
import unittest
import zlib
from pathlib import Path
from unittest.mock import patch

from tools.pes_model.pes18_dt36_nested_model_structural_census import (
    EXPECTED_SOURCE_SHA256,
    NestedModelCensusError,
    build_census,
)
from tools.pes_model.pes18_x360_database_extract import cri_cpk_file_crc32


def make_wesys(model_payload: bytes) -> bytes:
    compressed = zlib.compress(model_payload)
    return (
        b"\x01\x10\x00WESYS"
        + struct.pack(">II", len(compressed), len(model_payload))
        + compressed
    )


def fake_structural_report():
    return {
        "file": "sample.model",
        "model_version": 19,
        "section_count": 11,
        "bone_name_count": 2,
        "bone_names": ["sk_root", "sk_head"],
        "bone_matrix_count": 2,
        "bone_matrices_in_file_order": [{
            "bone_name": "sk_head",
            "values": [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0],
            "raw_float32_values": [1.0000001192092896, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0],
        }],
        "bone_groups": [{"global_ids": [0, 1], "names": ["sk_root", "sk_head"]}],
        "bone_group_sizes": [2],
        "geometry_count": 1,
        "mesh_count": 1,
        "geometries": [{
            "vertex_count": 3,
            "triangle_count": 1,
            "skinning_present": True,
            "skinning_descriptor_status": "complete",
            "weight_sum_min": 1.0,
            "weight_sum_max": 1.0,
            "vector_stats": {},
            "uv_stats": {"min": 0.0, "max": 1.0},
            "active_bone_index_histograms": [{
                "active_local_to_global_bone_counts": {
                    "0:0:sk_root": 3, "1:1:sk_head": 2
                }
            }],
        }],
        "meshes": [{
            "geometry_index": 0,
            "bone_group_size": 2,
            "bone_group_names": ["sk_root", "sk_head"],
            "material_pointer_nonzero": True,
        }],
        "validated": True,
    }


class NestedModelStructuralCensusTests(unittest.TestCase):
    def _fixture(self, *, enabled_crc=False, crc_mismatch=False, corrupt_wesys=False):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        source_path = Path(temp.name) / "dt36_x36.cpk"

        model = b"MODEL\x00\x00\x00" + b"\x00" * 128
        wrapper = make_wesys(model)
        if corrupt_wesys:
            wrapper = wrapper[:-2]
        outer_offset = 64
        child_content_base = 16
        model_relative_offset = 48
        model_absolute = outer_offset + child_content_base + model_relative_offset
        outer_bytes = bytearray(model_absolute + len(wrapper) + 64)
        outer_bytes[outer_offset + child_content_base:outer_offset + child_content_base + 4] = b"CPK "
        outer_bytes[model_absolute:model_absolute + len(wrapper)] = wrapper
        source_path.write_bytes(outer_bytes)

        crc = cri_cpk_file_crc32(wrapper) if enabled_crc else None
        if crc_mismatch and crc is not None:
            crc ^= 1
        parent_path = "common/character0/model/character/face/real/100117.cpk"
        model_path = (
            "common/character0/model/character/face/real/100117/face_high_x360.model"
        )
        nested = {
            "source": {
                "file": "dt36_x36.cpk",
                "size_bytes": len(outer_bytes),
                "sha256": EXPECTED_SOURCE_SHA256,
                "sha256_verification": "verified_by_workflow_source_pin",
                "nested_cpk_candidate_count": 1,
            },
            "entries": [{
                "path": parent_path,
                "status": "parsed",
                "outer_absolute_offset": outer_offset,
                "nested_cpk_size_bytes": len(outer_bytes) - outer_offset,
                "cpk_codec": "raw",
                "header": {
                    "ContentOffset": 128,
                    "TocOffset": 16,
                    "EnableFileCrc": 1 if enabled_crc else 0,
                },
                "asset_candidates": [{
                    "path": model_path,
                    "extension": ".model",
                    "file_size_stored": len(wrapper),
                    "extract_size_cpk": len(wrapper),
                    "file_offset_relative": model_relative_offset,
                    "entry_id": 117,
                    "toc_crc": crc,
                }],
            }],
        }
        prefix = {
            "source": {
                "file": "dt36_x36.cpk",
                "size_bytes": len(outer_bytes),
                "sha256": EXPECTED_SOURCE_SHA256,
                "sha256_verification": "verified_by_workflow_source_pin",
            },
            "summary": {
                "model_candidate_count": 1,
                "prefix_probed_count": 1,
                "animation_semantics_validated": False,
            },
            "models": [{
                "parent_cpk_path": parent_path,
                "path": model_path,
                "status": "prefix_probed",
                "validated_wesys_length_offsets": [0],
                "wesys_candidates": [{
                    "wrapper_offset": 0,
                    "compressed_size_matches_file_tail": True,
                    "zlib_header_looks_valid": True,
                }],
            }],
        }
        nested_path = Path(temp.name) / "nested.json"
        prefix_path = Path(temp.name) / "prefix.json"
        output_path = Path(temp.name) / "structural-census.json"
        nested_path.write_text(json.dumps(nested))
        prefix_path.write_text(json.dumps(prefix))
        return source_path, nested_path, prefix_path, output_path


    def test_strictly_decodes_wesys_and_runs_model_v19_structural_validator(self):
        source, nested, prefix, output = self._fixture()
        captured = {}

        def fake_inspect(path):
            captured["decoded"] = path.read_bytes()
            return fake_structural_report()

        with patch(
            "tools.pes_model.pes18_dt36_nested_model_structural_census.inspect_model",
            side_effect=fake_inspect,
        ):
            result = build_census(source, nested, prefix, output)

        row = result["models"][0]
        self.assertEqual(row["status"], "model_v19_structurally_validated")
        self.assertEqual(captured["decoded"][:8], b"MODEL\x00\x00\x00")
        self.assertEqual(row["structural_summary"]["model_version"], 19)
        self.assertEqual(row["structural_summary"]["bone_names"], ["sk_root", "sk_head"])
        self.assertEqual(row["structural_summary"]["active_weight_bone_names"], ["sk_head", "sk_root"])
        anchor = row["structural_summary"]["body_anchor_matrix_records"][0]
        self.assertEqual(anchor["values"][0], 1.0)
        self.assertEqual(anchor["raw_float32_values"][0], 1.0000001192092896)
        self.assertEqual(result["summary"]["strict_wesys_and_model_v19_validated_count"], 1)
        self.assertEqual(result["summary"]["total_triangle_count"], 1)
        self.assertFalse(result["summary"]["production_asset_approved"])
        self.assertTrue(output.is_file())

    def test_rejects_child_cpk_file_crc_mismatch(self):
        source, nested, prefix, output = self._fixture(
            enabled_crc=True, crc_mismatch=True
        )
        with patch(
            "tools.pes_model.pes18_dt36_nested_model_structural_census.inspect_model",
            side_effect=fake_structural_report,
        ) as inspect:
            result = build_census(source, nested, prefix, output)
        self.assertEqual(result["models"][0]["status"], "child_cpk_file_crc_mismatch")
        inspect.assert_not_called()

    def test_strict_wesys_failure_is_not_promoted_to_model_structure(self):
        source, nested, prefix, output = self._fixture(corrupt_wesys=True)
        result = build_census(source, nested, prefix, output)
        self.assertEqual(result["models"][0]["status"], "strict_wesys_decode_failed")
        self.assertEqual(result["summary"]["strict_wesys_and_model_v19_validated_count"], 0)

    def test_diagnostic_mode_classifies_incomplete_skinning_without_promoting_it(self):
        source, nested, prefix, output = self._fixture()

        def inspect_with_skinning_gate(path, allow_incomplete_skinning=False):
            if not allow_incomplete_skinning:
                raise ValueError("incomplete skinning descriptors")
            report = fake_structural_report()
            geometry = report["geometries"][0]
            geometry["skinning_present"] = False
            geometry["skinning_descriptor_status"] = "bone_indices_without_weights"
            geometry["weight_sum_min"] = None
            geometry["weight_sum_max"] = None
            geometry["active_bone_index_histograms"] = []
            return report

        with patch(
            "tools.pes_model.pes18_dt36_nested_model_structural_census.inspect_model",
            side_effect=inspect_with_skinning_gate,
        ):
            result = build_census(source, nested, prefix, output)

        row = result["models"][0]
        self.assertEqual(
            row["status"], "model_v19_geometry_validated_skinning_incomplete"
        )
        self.assertEqual(
            row["structural_summary"]["geometries"][0]["skinning_descriptor_status"],
            "bone_indices_without_weights",
        )
        self.assertEqual(
            result["summary"]["model_v19_geometry_validated_skinning_incomplete_count"],
            1,
        )
        self.assertEqual(result["summary"]["strict_wesys_and_model_v19_validated_count"], 0)
        self.assertEqual(result["summary"]["failed_or_skipped_count"], 0)
        self.assertEqual(result["summary"]["total_skin_unresolved_geometry_count"], 1)
        self.assertFalse(result["summary"]["production_asset_approved"])

    def test_rejects_prefix_row_without_valid_zlib_evidence(self):
        source, nested, prefix, output = self._fixture()
        data = json.loads(prefix.read_text())
        data["models"][0]["wesys_candidates"][0]["zlib_header_looks_valid"] = False
        prefix.write_text(json.dumps(data))
        result = build_census(source, nested, prefix, output)
        self.assertEqual(
            result["models"][0]["status"],
            "skipped_no_strict_offset_zero_wesys_evidence",
        )

    def test_stored_byte_budget_skips_model_before_read(self):
        source, nested, prefix, output = self._fixture()
        result = build_census(
            source, nested, prefix, output, max_total_stored_bytes=16
        )
        self.assertEqual(
            result["models"][0]["status"], "skipped_total_stored_read_budget"
        )
        self.assertEqual(result["summary"]["total_source_stored_bytes_read"], 0)

    def test_rejects_unverified_or_wrong_dt36_source(self):
        source, nested, prefix, output = self._fixture()
        data = json.loads(nested.read_text())
        data["source"]["sha256"] = "wrong-source"
        nested.write_text(json.dumps(data))
        with self.assertRaisesRegex(NestedModelCensusError, "SHA-256"):
            build_census(source, nested, prefix, output)


if __name__ == "__main__":
    unittest.main()
