import sys
import tempfile
import unittest
import zlib
from pathlib import Path
import struct

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_dds_payload_validation import inspect

def dds(width=4,height=4,fourcc=b"DXT1",mips=1,payload_size=None):
    block=8 if fourcc==b"DXT1" else 16
    expected=block
    payload=b"\x00"*(expected if payload_size is None else payload_size)
    head=b"DDS "+struct.pack("<7I",124,0x1007,height,width,len(payload),0,mips)
    head+=b"\x00"*44
    head+=struct.pack("<2I",32,4)+fourcc+struct.pack("<5I",0,0,0,0,0)
    head+=struct.pack("<5I",0x1000,0,0,0,0)
    assert len(head)==128
    return head+payload

def wrap(decoded, prefix=b""):
    packed=zlib.compress(decoded)
    header=b"\x01\x10\x01WESYS"+len(packed).to_bytes(4,"big")+len(decoded).to_bytes(4,"big")
    return prefix+header+packed

class DdsPayloadValidationTests(unittest.TestCase):
    def inspect_bytes(self, raw):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            p=root/"sample.dds"
            p.write_bytes(raw)
            return inspect(p,root)

    def test_valid_dxt1_mip_payload(self):
        row=self.inspect_bytes(wrap(dds()))
        seg=row["segments"][0]
        self.assertEqual(seg["segment_status"],"strict_complete")
        self.assertEqual(seg["dds_header_status"],"valid_dxt_mip_payload")
        self.assertEqual(seg["fourcc"],"DXT1")
        self.assertTrue(seg["mip_payload_matches"])

    def test_payload_length_mismatch_rejected(self):
        row=self.inspect_bytes(wrap(dds(payload_size=7)))
        self.assertEqual(row["segments"][0]["dds_header_status"],"dxt_mip_payload_size_mismatch")

    def test_complete_xml_segment_is_not_misidentified_as_dds(self):
        row=self.inspect_bytes(wrap(b"<materialset/>"))
        self.assertEqual(row["segments"][0]["segment_status"],"strict_complete")
        self.assertEqual(row["segments"][0]["dds_header_status"],"not_dds_or_short_header")

    def test_prefixed_partial_dds_not_accepted(self):
        raw=wrap(dds(),b"P"*4096)
        raw=raw[:-4]
        row=self.inspect_bytes(raw)
        self.assertNotEqual(row["segments"][0]["segment_status"],"strict_complete")

if __name__=="__main__":
    unittest.main()
