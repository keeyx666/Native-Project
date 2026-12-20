import sys
import tempfile
import unittest
import zlib
import struct
import json
from pathlib import Path
from contextlib import redirect_stdout
from io import StringIO
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_pointer_count_stride_audit import decode_wesys, inspect_payload, main


def make_payload():
    b = bytearray(188848)
    b[0x270:0x274] = (0x7F0).to_bytes(4, "big")
    b[0xAF4:0xB00] = struct.pack(">3I", 12, 4, 20)
    a = [0x990, 0xA64, 0xAFC, 0xB94]
    bb = [0xA40, 0xAD8, 0xB70, 0xC44]
    c = [0x84C, 0x8A0, 0x8F0, 0x940]
    for i in range(4):
        words = (1, a[i]-0x7F0, bb[i]-0x7F0, 0, c[i]-0x7F0)
        off = 0xB00 + i*20
        b[off:off+20] = struct.pack(">5I", *words)
    for i in range(4):
        start = [0x84C, 0x8A0, 0x8F0, 0x940][i]
        b[start:start+80] = struct.pack(">20f", *[float(j+i) for j in range(20)])
    b[0xAD8:0xAD8+28] = struct.pack(">14H", *([0,0,0,0,9,3,4,7,1,2,8,0,5,6]))
    return bytes(b)


def wrap(payload):
    packed = zlib.compress(payload)
    return b"\x01\x10\x01WESYS" + len(packed).to_bytes(4,"big") + len(payload).to_bytes(4,"big") + packed


class FaceV19PointerCountStrideTests(unittest.TestCase):
    def test_strict_wrapper_decode(self):
        payload = make_payload()
        self.assertEqual(decode_wesys(wrap(payload)), payload)

    def test_reject_compressed_size_mismatch(self):
        raw = bytearray(wrap(make_payload()))
        raw[8:12] = (1).to_bytes(4,"big")
        with self.assertRaisesRegex(ValueError, "compressed-size"):
            decode_wesys(bytes(raw))

    def test_section1_targets_and_candidate_c_partition(self):
        result = inspect_payload(make_payload(), "fixture")
        self.assertEqual(result["section1"]["record_count"], 4)
        self.assertEqual(len(result["target_order"]), 12)
        c = result["candidate_C_arithmetic"]["alternative_uniform_partition"]
        self.assertTrue(c["all_blocks_20_finite_float32_and_in_bounds"])
        self.assertEqual(c["stride_bytes"], 80)
        self.assertEqual(c["block_count"], 4)
        self.assertEqual(result["candidate_C_arithmetic"]["pointer_to_next_pointer_or_A0_gaps"], [4, 0, 0, 0])

    def test_root_section_header_overlap_is_reported(self):
        result = inspect_payload(make_payload())
        labels = [item["label"] for item in result["root_header_overlap"]]
        self.assertIn("A2", labels)
        self.assertIn("B1", labels)

    def test_out_of_bounds_candidate_rejected(self):
        b = bytearray(make_payload())
        off = 0xB00 + 3*20
        words = list(struct.unpack(">5I", b[off:off+20]))
        words[1] = 188848
        b[off:off+20] = struct.pack(">5I", *words)
        with self.assertRaisesRegex(ValueError, "out of bounds"):
            inspect_payload(bytes(b))

    def test_workflow_report_counts_complete_and_rejected_models(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            good = root/"one"; good.mkdir()
            bad = root/"two"; bad.mkdir()
            (good/"face_high_x360.model").write_bytes(wrap(make_payload()))
            (bad/"face_high_x360.model").write_bytes(b"not wesys")
            out = root/"report.json"
            with patch("sys.argv", ["audit", str(root), "--output", str(out)]), redirect_stdout(StringIO()):
                main()
            report = json.loads(out.read_text())
        self.assertEqual(report["summary"]["model_file_count"], 2)
        self.assertEqual(report["summary"]["strictly_audited_count"], 1)
        self.assertEqual(report["summary"]["not_a_complete_supported_sample_count"], 1)


if __name__ == "__main__":
    unittest.main()
