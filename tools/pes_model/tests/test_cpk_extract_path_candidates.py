import hashlib
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/cpk_extract_path_candidates.py")


class CpkPathCandidateExtractionTests(unittest.TestCase):
    def test_extracts_matching_raw_entries_and_records_compressed_and_unsafe_rows(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "sample.cpk"
            payload = bytearray(b"_" * 512)
            payload[100:108] = b"STADIUM!"
            payload[120:126] = b"GRASS!"
            payload[140:144] = b"NOPE"
            cpk.write_bytes(payload)
            report = {
                "size_bytes": len(payload),
                "sha256": hashlib.sha256(payload).hexdigest(),
                "header_values": {"ContentOffset": 100, "TocOffset": 80},
                "directory_entries": [
                    {"path": "common/bg/st001/scene.fmdl", "file_size": 8, "extract_size": 8, "file_offset": 20},
                    {"path": "common/bg/st001/grass.dds", "file_size": 6, "extract_size": 6, "file_offset": 40},
                    {"path": "common/bg/st001/compressed.fmdl", "file_size": 4, "extract_size": 8, "file_offset": 60},
                    {"path": "../outside/st001/leak.fmdl", "file_size": 4, "extract_size": 4, "file_offset": 40},
                    {"path": "common/face/face.fmdl", "file_size": 4, "extract_size": 4, "file_offset": 40},
                ],
            }
            report_path = root / "inventory.json"
            report_path.write_text(json.dumps(report), encoding="utf-8")
            output = root / "out"
            subprocess.run([
                sys.executable, str(SCRIPT), str(cpk), str(report_path),
                "--output", str(output), "--match-regex", "stadium|st001",
                "--extensions", ".fmdl,.dds", "--max-total-mb", "1"
            ], check=True, capture_output=True, text=True)

            self.assertEqual(
                (output / "sample/common/bg/st001/scene.fmdl").read_bytes(), b"STADIUM!"
            )
            self.assertEqual(
                (output / "sample/common/bg/st001/grass.dds").read_bytes(), b"GRASS!"
            )
            rows = json.loads((output / "sample-path-extraction-manifest.json").read_text())["entries"]
            status = {row["path"]: row["status"] for row in rows}
            self.assertEqual(status["common/bg/st001/scene.fmdl"], "extracted_raw")
            self.assertEqual(status["common/bg/st001/grass.dds"], "extracted_raw")
            self.assertEqual(status["common/bg/st001/compressed.fmdl"], "compressed_entry_not_decoded")
            self.assertEqual(status["../outside/st001/leak.fmdl"], "unsafe_archive_path")
            self.assertNotIn("common/face/face.fmdl", status)

    def test_refuses_size_or_hash_mismatch(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "sample.cpk"
            cpk.write_bytes(b"CPK sample bytes")
            report = {
                "size_bytes": cpk.stat().st_size,
                "sha256": "0" * 64,
                "header_values": {"ContentOffset": 1, "TocOffset": 1},
                "directory_entries": [],
            }
            report_path = root / "inventory.json"
            report_path.write_text(json.dumps(report), encoding="utf-8")
            result = subprocess.run([
                sys.executable, str(SCRIPT), str(cpk), str(report_path),
                "--output", str(root / "out"), "--match-regex", ".*"
            ], capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("SHA-256 does not match", result.stderr)

    def test_refuses_unvalidated_offsets(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "sample.cpk"
            cpk.write_bytes(b"x" * 64)
            report = {
                "size_bytes": 64,
                "sha256": hashlib.sha256(cpk.read_bytes()).hexdigest(),
                "header_values": {},
                "directory_entries": [],
            }
            report_path = root / "inventory.json"
            report_path.write_text(json.dumps(report), encoding="utf-8")
            result = subprocess.run([
                sys.executable, str(SCRIPT), str(cpk), str(report_path),
                "--output", str(root / "out"), "--match-regex", ".*"
            ], capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("refusing extraction", result.stderr)



    def test_creates_empty_candidate_directory_when_no_paths_match(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cpk = root / "sample.cpk"
            cpk.write_bytes(b"CPK sample bytes")
            report = {
                "size_bytes": cpk.stat().st_size,
                "sha256": hashlib.sha256(cpk.read_bytes()).hexdigest(),
                "header_values": {"ContentOffset": 1, "TocOffset": 1},
                "directory_entries": [],
            }
            report_path = root / "inventory.json"
            report_path.write_text(json.dumps(report), encoding="utf-8")
            output = root / "out"
            subprocess.run([
                sys.executable, str(SCRIPT), str(cpk), str(report_path),
                "--output", str(output), "--match-regex", "stadium"
            ], check=True, capture_output=True, text=True)
            self.assertTrue((output / "sample").is_dir())
            manifest = json.loads((output / "sample-path-extraction-manifest.json").read_text())
            self.assertEqual(manifest["candidate_count"], 0)

if __name__ == "__main__":
    unittest.main()
