import zlib
import unittest
from unittest.mock import patch

from tools.pes_model.pes18_mini_patch_payload_probe import (
    ProbeError,
    decode_cpk_entry,
    inspect_nested_cpks,
    summarize_cpk_report,
)


class MiniPatchPayloadProbeTests(unittest.TestCase):
    def test_raw_payload_is_returned_without_codec_change(self):
        payload = b"body-skeleton"
        decoded, codec = decode_cpk_entry(
            payload, len(payload), max_output_bytes=1024
        )
        self.assertEqual(decoded, payload)
        self.assertEqual(codec, "raw")

    def test_zlib_payload_is_decoded_to_exact_declared_size(self):
        payload = b"face-mesh-payload" * 100
        stored = zlib.compress(payload)
        decoded, codec = decode_cpk_entry(
            stored, len(payload), max_output_bytes=4096
        )
        self.assertEqual(decoded, payload)
        self.assertEqual(codec, "zlib")

    def test_rejects_declared_output_over_configured_cap(self):
        with self.assertRaises(ProbeError):
            decode_cpk_entry(b"x", 4097, max_output_bytes=4096)

    def test_rejects_non_zlib_compressed_entry(self):
        with self.assertRaises(ProbeError):
            decode_cpk_entry(b"not-zlib", 32, max_output_bytes=1024)

    def test_summarizes_nested_cpk_and_animation_paths(self):
        report = {
            "directory_entries": [
                {
                    "path": "common/face/face.cpk",
                    "file_size": 120,
                    "extract_size": 120,
                    "file_offset": 1000,
                    "id": 1,
                },
                {
                    "path": "common/anime/demo.gani",
                    "file_size": 40,
                    "extract_size": 40,
                    "file_offset": 1120,
                    "id": 2,
                },
            ]
        }
        summary = summarize_cpk_report(report)
        self.assertEqual(summary["nested_cpk_count"], 1)
        self.assertEqual(summary["nested_cpk_candidates"][0]["path"], "common/face/face.cpk")
        self.assertEqual(summary["skeleton_clip_count"], 1)
        self.assertEqual(summary["skeleton_clip_candidates"][0]["path"], "common/anime/demo.gani")

    def test_inspects_a_bounded_nested_cpk_and_reports_child_clip(self):
        payload = b"CPK " + bytes(range(1, 80))
        stored = zlib.compress(payload)
        row = {
            "path": "common/face/face_assets.cpk",
            "file_size": len(stored),
            "extract_size": len(payload),
            "file_offset": 2048,
        }
        fake_child_report = {
            "header_values": {"CpkMode": 3},
            "directory_entries": [
                {
                    "path": "common/anime/face/sample.gani",
                    "file_size": 64,
                    "extract_size": 64,
                    "file_offset": 4096,
                }
            ],
        }
        with patch(
            "tools.pes_model.pes18_mini_patch_payload_probe.inventory_cpk_reader",
            return_value=fake_child_report,
        ), patch(
            "tools.pes_model.pes18_mini_patch_payload_probe.has_usable_cpk_directory",
            return_value=True,
        ) as usable:
            result = inspect_nested_cpks(
                lambda offset, length: stored[offset - 2048:offset - 2048 + length],
                [row],
                display_name="face.cpk",
                total_budget=1024,
            )
        self.assertEqual(result["nested_cpk_count"], 1)
        self.assertEqual(result["nested_cpk_parsed_count"], 1)
        child = result["children"][0]
        self.assertEqual(child["status"], "parsed")
        self.assertEqual(child["codec"], "zlib")
        self.assertEqual(child["skeleton_clip_count"], 1)
        self.assertEqual(
            child["skeleton_clip_candidates"][0]["path"],
            "common/anime/face/sample.gani",
        )
        usable.assert_called_once_with(fake_child_report)


if __name__ == "__main__":
    unittest.main()
