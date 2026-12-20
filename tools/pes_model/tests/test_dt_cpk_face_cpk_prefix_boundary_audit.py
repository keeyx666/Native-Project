import json
import tempfile
import unittest
import zipfile
from pathlib import Path

from tools.pes_model.dt_cpk_face_cpk_prefix_boundary_audit import audit

class FaceCpkPrefixBoundaryAuditTests(unittest.TestCase):
    def make_archive(self, root: Path, *, mismatch=False):
        cpk = bytearray(b"X" * 12000)
        payload = b"P" * 4096 + b"\x01\x10\x01WESYS" + b"Z" * 32
        cpk[5000:5000 + len(payload)] = payload
        eye_offset = 5000 + len(payload) + 100
        cpk[eye_offset:eye_offset+16] = b"E" * 16
        extracted = (b"Q" + payload[1:]) if mismatch else payload
        entries = [
            {"source_cpk":"cpk_001.cpk","family":"face_normal.dds","entry_path":"face_normal.dds","file_offset":5000,"file_size":len(payload),"extracted_path":"cpk_001/face_normal.dds"},
            {"source_cpk":"cpk_001.cpk","family":"eye_occlusion.dds","entry_path":"eye_occlusion.dds","file_offset":eye_offset,"file_size":16,"extracted_path":"cpk_001/eye_occlusion.dds"},
        ]
        inventory = [{"path":"cpk_001/face_normal.dds","segments":[{"header_offset":4096}]}]
        path = root / "fixture.zip"
        with zipfile.ZipFile(path,"w") as z:
            z.writestr("nested-cpk-source/cpk_001.cpk",bytes(cpk))
            z.writestr("extracted/cpk_001/face_normal.dds",extracted)
            z.writestr("extracted/cpk_001/eye_occlusion.dds",b"E"*16)
            z.writestr("dt-cpk-face-asset-entry-byte-audit.json",json.dumps({"entries":entries}))
            z.writestr("dt-cpk-wesys-segment-inventory.json",json.dumps({"files":inventory}))
        return path

    def test_prefix_is_inside_exact_raw_cpk_entry_range(self):
        with tempfile.TemporaryDirectory() as td:
            result=audit(self.make_archive(Path(td)))
        self.assertTrue(result["all_raw_cpk_ranges_match_extracted"])
        row=next(x for x in result["rows"] if x["family"]=="face_normal.dds")
        self.assertEqual(row["embedded_prefix_length"],4096)
        self.assertEqual(row["cpk_file_offset"],5000)

    def test_cpk_range_mismatch_fails_closed(self):
        with tempfile.TemporaryDirectory() as td:
            with self.assertRaisesRegex(ValueError,"differs from extraction"):
                audit(self.make_archive(Path(td),mismatch=True))

    def test_non_wesys_target_is_kept_with_null_header_offset(self):
        with tempfile.TemporaryDirectory() as td:
            result=audit(self.make_archive(Path(td)))
        row=next(x for x in result["rows"] if x["family"]=="eye_occlusion.dds")
        self.assertIsNone(row["wesys_header_offset"])

    def test_entry_out_of_bounds_fails_closed(self):
        with tempfile.TemporaryDirectory() as td:
            path=self.make_archive(Path(td))
            with zipfile.ZipFile(path) as z:
                files={n:z.read(n) for n in z.namelist()}
            doc=json.loads(files["dt-cpk-face-asset-entry-byte-audit.json"])
            doc["entries"][0]["file_offset"]=11999
            files["dt-cpk-face-asset-entry-byte-audit.json"]=json.dumps(doc).encode()
            with zipfile.ZipFile(path,"w") as z:
                for name,data in files.items(): z.writestr(name,data)
            with self.assertRaisesRegex(ValueError,"out of bounds"):
                audit(path)

if __name__ == "__main__":
    unittest.main()
