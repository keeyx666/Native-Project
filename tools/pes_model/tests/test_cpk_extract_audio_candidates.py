import hashlib
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/cpk_extract_audio_candidates.py")

class AudioCandidateExtractionTests(unittest.TestCase):
    def test_extracts_only_bounded_uncompressed_candidates_and_records_skips(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            cpk = root / "sample.cpk"
            payload = bytearray(b"_" * 512)
            payload[150:162] = b"RIFFWAVEdata"
            payload[200:208] = b"COMPRESS"
            cpk.write_bytes(payload)
            digest = hashlib.sha256(payload).hexdigest()
            report = {
                "cpk": "sample.cpk",
                "size_bytes": len(payload),
                "sha256": digest,
                "header_values": {"ContentOffset": 100, "TocOffset": 80},
                "candidates": [
                    {"path": "common/sound/goal.wav", "categories": ["effects"],
                     "file_size": 12, "extract_size": 12, "file_offset": 70},
                    {"path": "common/sound/voice.bin", "categories": ["voice"],
                     "file_size": 8, "extract_size": 16, "file_offset": 120},
                    {"path": "common/sound/oob.adx", "categories": ["effects"],
                     "file_size": 50, "extract_size": 50, "file_offset": 1000},
                ],
            }
            report_path = root / "candidates.json"
            report_path.write_text(json.dumps(report))
            output = root / "out"
            subprocess.run(
                [sys.executable, str(SCRIPT), str(cpk), str(report_path),
                 "--output", str(output)],
                check=True, capture_output=True, text=True,
            )
            extracted = output / "common" / "sound" / "goal.wav"
            self.assertEqual(extracted.read_bytes(), b"RIFFWAVEdata")
            manifest = json.loads((output / "audio-extraction-manifest.json").read_text())
            statuses = {entry["path"]: entry["status"] for entry in manifest["entries"]}
            self.assertEqual(statuses["common/sound/goal.wav"], "extracted_raw")
            self.assertEqual(statuses["common/sound/voice.bin"], "compressed_entry_not_decoded")
            self.assertEqual(statuses["common/sound/oob.adx"], "out_of_bounds")

    def test_refuses_archive_with_hash_mismatch(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            cpk = root / "sample.cpk"
            cpk.write_bytes(b"not-the-recorded-archive")
            report = root / "candidates.json"
            report.write_text(json.dumps({
                "size_bytes": cpk.stat().st_size,
                "sha256": "0" * 64,
                "header_values": {"ContentOffset": 1, "TocOffset": 1},
                "candidates": [],
            }))
            result = subprocess.run(
                [sys.executable, str(SCRIPT), str(cpk), str(report),
                 "--output", str(root / "out")],
                capture_output=True, text=True,
            )
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("SHA-256 does not match", result.stderr)

if __name__ == "__main__":
    unittest.main()
