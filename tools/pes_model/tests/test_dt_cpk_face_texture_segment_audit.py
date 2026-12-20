import sys, unittest, zlib
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_texture_segment_audit import scan_segments


def wrapper(payload: bytes, offset: int = 0) -> bytes:
    compressed = zlib.compress(payload)
    header = (b"\x01\x10\x01WESYS" + len(compressed).to_bytes(4, "big")
              + len(payload).to_bytes(4, "big"))
    return b"P" * offset + header + compressed


class TextureSegmentAuditTests(unittest.TestCase):
    def test_strict_complete_at_byte_zero(self):
        result = scan_segments(wrapper(b"DDS " + b"x" * 100))
        self.assertEqual(result["wesys_marker_offsets"], [3])
        self.assertEqual(result["segments"][0]["status"], "strict_complete")

    def test_strict_complete_at_nonzero_offset(self):
        result = scan_segments(wrapper(b"DDS " + b"y" * 50, 4096))
        self.assertEqual(result["segments"][0]["wrapper_start"], 4096)
        self.assertEqual(result["segments"][0]["status"], "strict_complete")

    def test_truncated_stream_is_incomplete(self):
        raw = wrapper(b"DDS " + b"z" * 100, 4096)
        result = scan_segments(raw[:-4])
        self.assertEqual(result["segments"][0]["status"], "incomplete_stream")

    def test_no_marker_is_not_labeled_corrupt(self):
        result = scan_segments(b"opaque" * 100)
        self.assertEqual(result["classification"], "no_wesys_marker_found")
        self.assertEqual(result["segments"], [])

    def test_zlib_error_is_distinguished(self):
        data = b"not a zlib stream"
        header = (b"\x01\x10\x01WESYS" + len(data).to_bytes(4, "big")
                  + (100).to_bytes(4, "big"))
        result = scan_segments(header + data)
        self.assertEqual(result["segments"][0]["status"], "zlib_error")


if __name__ == "__main__":
    unittest.main()
