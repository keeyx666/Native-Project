import tempfile
import unittest
import zlib
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_model_wrapper_inventory import inspect

MODEL = b"MODEL\0\0\0" + b"sample-model-payload"

def wrapped_model(prefix_size=0, truncate=False):
    compressed = zlib.compress(MODEL)
    if truncate:
        compressed = compressed[:-3]
    prefix = bytes((i * 37 + 11) & 0xFF for i in range(prefix_size))
    # PES WESYS header: 3-byte preamble, WESYS signature, sizes, zlib stream.
    # This fixture mirrors the observed file-origin size field when prefix exists.
    total = prefix + b"\x01\x10\x01WESYS"
    declared_compressed = len(total) + 8 + len(compressed) - 16
    total += declared_compressed.to_bytes(4, "big")
    total += len(MODEL).to_bytes(4, "big")
    return total + compressed

class WrapperInventoryTests(unittest.TestCase):
    def inspect_bytes(self, raw):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            p = root / "face_high_x360.model"
            p.write_bytes(raw)
            return inspect(p, root)

    def test_zero_offset_wrapper(self):
        row = self.inspect_bytes(wrapped_model(0))
        self.assertEqual(row["classification"], "wesys_model_candidate_valid")
        self.assertEqual(row["wrapper_header_offset"], 0)
        self.assertTrue(row["zlib_eof"])

    def test_4k_prefix_wrapper(self):
        row = self.inspect_bytes(wrapped_model(4096))
        self.assertEqual(row["classification"], "wesys_model_candidate_valid")
        self.assertEqual(row["wrapper_header_offset"], 4096)
        self.assertEqual(row["compressed_size_minus_payload"], 4096)
        self.assertTrue(row["declared_compressed_matches_file_minus_16"])

    def test_8k_prefix_wrapper(self):
        row = self.inspect_bytes(wrapped_model(8192))
        self.assertEqual(row["classification"], "wesys_model_candidate_valid")
        self.assertEqual(row["wrapper_header_offset"], 8192)
        self.assertEqual(row["compressed_size_minus_payload"], 8192)

    def test_truncated_stream_is_not_accepted(self):
        row = self.inspect_bytes(wrapped_model(4096, truncate=True))
        self.assertEqual(row["classification"], "wesys_model_stream_incomplete")
        self.assertFalse(row["zlib_eof"])

if __name__ == "__main__":
    unittest.main()
