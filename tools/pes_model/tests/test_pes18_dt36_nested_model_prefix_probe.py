import json
import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_dt36_nested_model_prefix_probe import (
    ModelPrefixProbeError,
    probe_nested_model_prefixes,
)


class NestedModelPrefixProbeTests(unittest.TestCase):
    def _fixture(self, *, wrapper_offset=4096, model_size=9000):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        outer = Path(temp.name) / "dt36_x36.cpk"
        outer_bytes = bytearray(outer and 64 + 64 + model_size + 32)
        outer_offset = 64
        nested_size = model_size + 64
        child_base = 16
        model_file_offset = 48
        model_absolute = outer_offset + child_base + model_file_offset
        model = bytearray(model_size)
        if wrapper_offset is not None:
            model[wrapper_offset + 3:wrapper_offset + 8] = b"WESYS"
            compressed_size = model_size - wrapper_offset - 16
            struct.pack_into(">II", model, wrapper_offset + 8, compressed_size, 123456)
            model[wrapper_offset + 16:wrapper_offset + 18] = b"\x78\x9c"
        outer_bytes[outer_offset + child_base:outer_offset + child_base + 4] = b"CPK "
        outer_bytes[model_absolute:model_absolute + model_size] = model
        outer.write_bytes(outer_bytes)

        nested = {
            "source": {
                "file": "dt36_x36.cpk",
                "size_bytes": len(outer_bytes),
                "sha256": "pinned-test-sha",
                "sha256_verification": "verified_by_workflow_source_pin",
                "nested_cpk_candidate_count": 1,
            },
            "entries": [{
                "path": "common/character0/model/character/face/real/100117.cpk",
                "status": "parsed",
                "outer_absolute_offset": outer_offset,
                "nested_cpk_size_bytes": nested_size,
                "cpk_codec": "raw",
                "header": {
                    "ContentOffset": 128,
                    "TocOffset": 16,
                    "EnableFileCrc": None,
                },
                "asset_candidates": [{
                    "path": "common/character0/model/character/face/real/100117/face_high_x360.model",
                    "extension": ".model",
                    "file_size_stored": model_size,
                    "extract_size_cpk": model_size,
                    "file_offset_relative": model_file_offset,
                    "entry_id": 9,
                    "toc_crc": None,
                }],
            }],
        }
        inventory_path = Path(temp.name) / "nested.json"
        inventory_path.write_text(json.dumps(nested))
        output = Path(temp.name) / "prefix-report.json"
        return outer, inventory_path, output

    def test_finds_wesys_wrapper_at_four_kib_and_checks_length_fields(self):
        outer, inventory, output = self._fixture(wrapper_offset=4096)
        report = probe_nested_model_prefixes(
            outer, inventory, output, prefix_bytes=8192, max_total_read_bytes=20000
        )
        row = report["models"][0]
        self.assertEqual(row["status"], "prefix_probed")
        self.assertEqual(row["validated_wesys_length_offsets"], [4096])
        self.assertEqual(row["known_prefix_offset_matches"], [4096])
        candidate = row["wesys_candidates"][0]
        self.assertTrue(candidate["compressed_size_matches_file_tail"])
        self.assertTrue(candidate["zlib_header_looks_valid"])
        self.assertEqual(report["summary"]["known_prefix_offset_matches"], {"4096": 1})
        saved = json.loads(output.read_text())
        self.assertEqual(saved["source"]["sha256"], "pinned-test-sha")

    def test_no_wesys_marker_is_reported_without_promoting_model(self):
        outer, inventory, output = self._fixture(wrapper_offset=None)
        report = probe_nested_model_prefixes(
            outer, inventory, output, prefix_bytes=1024, max_total_read_bytes=20000
        )
        row = report["models"][0]
        self.assertEqual(row["status"], "prefix_probed")
        self.assertEqual(row["wesys_candidates"], [])
        self.assertEqual(report["summary"]["known_prefix_offset_matches"], {})
        self.assertFalse(report["summary"]["animation_semantics_validated"])

    def test_total_budget_caps_raw_prefix_reads(self):
        outer, inventory, output = self._fixture(wrapper_offset=4096)
        report = probe_nested_model_prefixes(
            outer, inventory, output, prefix_bytes=8192, max_total_read_bytes=1024
        )
        self.assertEqual(report["summary"]["source_bytes_read"], 1024)
        self.assertEqual(report["models"][0]["status"], "prefix_probed")
        self.assertEqual(report["models"][0]["prefix_bytes_read"], 1024)

    def test_rejects_nested_inventory_for_wrong_outer_source_size(self):
        outer, inventory, output = self._fixture()
        data = json.loads(inventory.read_text())
        data["source"]["size_bytes"] += 1
        inventory.write_text(json.dumps(data))
        with self.assertRaisesRegex(ModelPrefixProbeError, "size differs"):
            probe_nested_model_prefixes(outer, inventory, output)

    def test_rejects_path_traversal_candidate(self):
        outer, inventory, output = self._fixture()
        data = json.loads(inventory.read_text())
        data["entries"][0]["asset_candidates"][0]["path"] = "../face.model"
        inventory.write_text(json.dumps(data))
        with self.assertRaisesRegex(ModelPrefixProbeError, "unsafe nested model path"):
            probe_nested_model_prefixes(outer, inventory, output)


if __name__ == "__main__":
    unittest.main()
