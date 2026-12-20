import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_texture_readiness import classify

class FaceTextureReadinessTests(unittest.TestCase):
    def test_valid_dds_wins(self):
        row={"segments":[{"segment_status":"strict_complete","dds_header_status":"valid_dxt_mip_payload"}]}
        self.assertEqual(classify(row),"valid_dds")

    def test_incomplete_stream_is_not_ready(self):
        row={"segments":[{"segment_status":"incomplete_stream","decoded_prefix_hex":"44445320"}]}
        self.assertEqual(classify(row),"incomplete_stream")

    def test_zlib_error_is_not_ready(self):
        row={"segments":[{"segment_status":"zlib_error"}]}
        self.assertEqual(classify(row),"zlib_error")

    def test_no_wrapper_is_distinguished(self):
        self.assertEqual(classify(None),"no_aligned_wesys_header")

    def test_complete_xml_segment_is_not_dds(self):
        row={"segments":[{"segment_status":"strict_complete","dds_header_status":"not_dds_or_short_header"}]}
        self.assertEqual(classify(row),"complete_non_dds_segment")

if __name__=="__main__":
    unittest.main()
