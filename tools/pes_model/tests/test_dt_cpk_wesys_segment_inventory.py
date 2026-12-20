import sys
import tempfile
import unittest
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_wesys_segment_inventory import inspect

def header(compressed, decoded):
    return b"\x01\x10\x01WESYS" + compressed.to_bytes(4, "big") + decoded.to_bytes(4, "big")

def make_file(prefix, payload, decoded, global_size=False):
    total_len=len(prefix)+16+len(payload)
    comp=total_len-16 if global_size else len(payload)
    return prefix+header(comp,decoded)+payload

class WesysSegmentInventoryTests(unittest.TestCase):
    def inspect_bytes(self, raw):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            p=root/"sample.bin"
            p.write_bytes(raw)
            return inspect(p,root)

    def test_single_offset_zero_complete_segment(self):
        decoded=b"<root/>"
        compressed=zlib.compress(decoded)
        row=self.inspect_bytes(make_file(b"",compressed,len(decoded),True))
        seg=row["segments"][0]
        self.assertEqual(seg["classification"],"complete_segment")
        self.assertEqual(seg["size_field_basis"],"whole_file_minus_16")
        self.assertEqual(seg["decoded_kind"],"XML")

    def test_prefixed_global_size_complete_segment(self):
        decoded=b"MODEL\0\0\0test"
        compressed=zlib.compress(decoded)
        row=self.inspect_bytes(make_file(b"P"*4096,compressed,len(decoded),True))
        seg=row["segments"][0]
        self.assertEqual(seg["header_offset"],4096)
        self.assertEqual(seg["classification"],"complete_segment")
        self.assertEqual(seg["size_field_basis"],"whole_file_minus_16")
        self.assertEqual(seg["decoded_kind"],"MODEL")

    def test_two_wrappers_keep_local_metadata_segment_separate(self):
        meta=b"<materialset/>"
        meta_z=zlib.compress(meta)
        prefix=b"P"*2048
        first=make_file(prefix,meta_z,len(meta),False)
        pad=b"\x00"*(4096-len(first))
        main=b"DDS "+b"\x00"*12
        main_z=zlib.compress(main)
        second_header=header(4096+16+len(main_z)-16,len(main))
        raw=first+pad+second_header+main_z
        row=self.inspect_bytes(raw)
        self.assertEqual(len(row["segments"]),2)
        self.assertEqual(row["segments"][0]["header_offset"],2048)
        self.assertEqual(row["segments"][0]["classification"],"complete_segment")
        self.assertEqual(row["segments"][0]["decoded_kind"],"XML")
        self.assertEqual(row["segments"][1]["header_offset"],4096)
        self.assertEqual(row["segments"][1]["classification"],"complete_segment")
        self.assertEqual(row["segments"][1]["decoded_kind"],"DDS")

    def test_truncated_payload_is_not_marked_complete(self):
        decoded=b"MODEL\0\0\0long payload"
        compressed=zlib.compress(decoded)[:-3]
        row=self.inspect_bytes(make_file(b"P"*4096,compressed,len(decoded),True))
        self.assertNotEqual(row["segments"][0]["classification"],"complete_segment")
        self.assertFalse(row["segments"][0]["zlib_eof"])

if __name__ == "__main__":
    unittest.main()
