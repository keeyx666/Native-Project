import sys
import tempfile
import unittest
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_wesys_region_inventory import inspect

def wrapper(decoded):
    packed=zlib.compress(decoded)
    return b"\x01\x10\x01WESYS"+len(packed).to_bytes(4,"big")+len(decoded).to_bytes(4,"big")+packed

class WesysRegionInventoryTests(unittest.TestCase):
    def inspect_bytes(self, raw):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            p=root/"sample.bin"
            p.write_bytes(raw)
            return inspect(p,root)

    def test_leading_region_and_inter_segment_gap_are_hashed(self):
        prefix=b"P"*32
        first=wrapper(b"<meta/>")
        gap=b"XYZ"
        second=wrapper(b"DDS "+b"\x00"*124)
        row=self.inspect_bytes(prefix+first+gap+second)
        self.assertEqual(row["leading_region"]["length"],32)
        self.assertEqual(row["leading_region"]["nonzero_bytes"],32)
        self.assertEqual(len(row["inter_segment_gaps"]),1)
        self.assertEqual(row["inter_segment_gaps"][0]["length"],3)
        self.assertEqual(row["inter_segment_gaps"][0]["first16_hex"],b"XYZ".hex())

    def test_zero_length_leading_region_is_not_reported(self):
        row=self.inspect_bytes(wrapper(b"<meta/>"))
        self.assertIsNone(row["leading_region"])

    def test_no_wesys_header_returns_none(self):
        self.assertIsNone(self.inspect_bytes(b"plain bytes without wrapper"))

if __name__=="__main__":
    unittest.main()
