import importlib.util
import struct
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/acb_cue_inventory.py")
SPEC = importlib.util.spec_from_file_location("acb_cue_inventory", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class Afs2HeaderTests(unittest.TestCase):
    def test_reads_little_endian_ids_and_n_plus_one_offsets(self):
        with tempfile.TemporaryDirectory() as td:
            path = Path(td) / "fixture.awb"
            count = 2
            offset_size = 4
            id_size = 2
            ids = struct.pack("<HH", 101, 202)
            offset_start = 16 + count * id_size
            table_end = offset_start + (count + 1) * offset_size
            payloads = b"\x00\x00HCA\x00A\x00\x00HCA\x00B"
            offsets = struct.pack("<III", table_end, table_end + 6, table_end + len(payloads))
            header = (
                b"AFS2"
                + bytes((1, offset_size, id_size, 0))
                + struct.pack("<IHH", count, 16, 0)
            )
            path.write_bytes(header + ids + offsets + payloads)

            result = MODULE.parse_afs2(path)

            self.assertEqual(result["count"], count)
            self.assertEqual(result["ids_le"], [101, 202])
            self.assertEqual(result["offsets"], [table_end, table_end + 6, len(path.read_bytes())])
            self.assertEqual(result["offset_endian"], "little")
            self.assertEqual(result["data"][result["offsets"][0]:result["offsets"][1]], payloads[:6])
            self.assertEqual(result["data"][result["offsets"][1]:result["offsets"][2]], payloads[6:])

    def test_rejects_non_monotonic_offset_table(self):
        with tempfile.TemporaryDirectory() as td:
            path = Path(td) / "bad.awb"
            count = 2
            offset_size = 4
            id_size = 2
            offset_start = 16 + count * id_size
            table_end = offset_start + (count + 1) * offset_size
            header = b"AFS2" + bytes((1, offset_size, id_size, 0)) + struct.pack("<IHH", count, 16, 0)
            ids = struct.pack("<HH", 1, 2)
            offsets = struct.pack("<III", table_end, table_end + 8, table_end + 4)
            path.write_bytes(header + ids + offsets + b"x" * 16)

            with self.assertRaisesRegex(ValueError, "no plausible monotonic AFS2 offset table"):
                MODULE.parse_afs2(path)


if __name__ == "__main__":
    unittest.main()
