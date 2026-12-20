import sys
import tempfile
import unittest
import zlib
from pathlib import Path

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from dt_cpk_wesys_opaque_region_characterization import inspect, entropy

def wrap(data):
    packed=zlib.compress(data)
    return b"\x01\x10\x01WESYS"+len(packed).to_bytes(4,"big")+len(data).to_bytes(4,"big")+packed

class OpaqueRegionCharacterizationTests(unittest.TestCase):
    def test_leading_region_statistics_are_reported(self):
        prefix=bytes(range(256))*16
        raw=prefix+wrap(b"MODEL payload")
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp); p=root/"player"/"face.model"
            p.parent.mkdir(); p.write_bytes(raw)
            row=inspect(p,root)
        self.assertEqual(row["prefix_length"],4096)
        self.assertEqual(row["distinct_byte_values"],256)
        self.assertEqual(row["zero_byte_count"],16)
        self.assertAlmostEqual(row["shannon_entropy_bits_per_byte"],8.0)
        self.assertEqual(row["known_signature_at_prefix_start"],[])

    def test_offset_zero_header_has_no_leading_region(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp); p=root/"face.model"
            p.write_bytes(wrap(b"MODEL payload"))
            self.assertIsNone(inspect(p,root))

    def test_entropy_empty_buffer_is_zero(self):
        self.assertEqual(entropy(b""),0.0)

if __name__=="__main__":
    unittest.main()
