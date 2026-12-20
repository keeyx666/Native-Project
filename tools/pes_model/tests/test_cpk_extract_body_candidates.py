import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/cpk_extract_body_candidates.py")

class BodyCandidateExtractionTests(unittest.TestCase):
    def test_extracts_only_raw_bounded_body_candidate_and_records_skips(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            cpk = root / "sample.cpk"
            payload = bytearray(b"_" * 256)
            payload[100:108] = b"BODYDATA"
            payload[120:126] = b"FACE!!"
            cpk.write_bytes(payload)
            report = {
                "header_values": {"ContentOffset": 100, "TocOffset": 80},
                "directory_entries": [
                    {"path": "common/body/torso.model", "file_size": 8, "extract_size": 8, "file_offset": 20},
                    {"path": "common/body/torso_compressed.model", "file_size": 6, "extract_size": 12, "file_offset": 40},
                    {"path": "common/face/face_high.model", "file_size": 6, "extract_size": 6, "file_offset": 20},
                ],
            }
            report_path = root / "sample.json"
            report_path.write_text(json.dumps(report))
            out = root / "out"
            subprocess.run(
                [sys.executable, str(SCRIPT), str(cpk), str(report_path), "--output", str(out)],
                check=True, capture_output=True, text=True,
            )
            extracted = out / "sample" / "common" / "body" / "torso.model"
            self.assertEqual(extracted.read_bytes(), b"BODYDATA")
            manifest = json.loads((out / "sample-extraction-manifest.json").read_text())
            statuses = {row["path"]: row["status"] for row in manifest["entries"]}
            self.assertEqual(statuses["common/body/torso.model"], "extracted_raw")
            self.assertEqual(statuses["common/body/torso_compressed.model"], "compressed_not_extracted")
            self.assertNotIn("common/face/face_high.model", statuses)

    def test_refuses_missing_cpk_offsets(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            cpk = root / "sample.cpk"
            cpk.write_bytes(b"_" * 32)
            report = root / "sample.json"
            report.write_text(json.dumps({"header_values": {}, "directory_entries": []}))
            result = subprocess.run(
                [sys.executable, str(SCRIPT), str(cpk), str(report), "--output", str(root / "out")],
                capture_output=True, text=True,
            )
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("refusing extraction", result.stderr)

if __name__ == "__main__":
    unittest.main()
