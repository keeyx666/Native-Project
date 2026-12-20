import json, tempfile, unittest, zipfile, zlib
from pathlib import Path
from tools.pes_model.dt_cpk_face_wesys_size_field_audit import inspect_archive

class WesysSizeFieldAuditTests(unittest.TestCase):
    def archive(self, offset=4096, decoded=b"DDS "+b"X"*20, truncate=0):
        tmp=tempfile.NamedTemporaryFile(suffix=".zip",delete=False); tmp.close()
        path=Path(tmp.name); comp=zlib.compress(decoded)
        # Header stores whole-file-minus-16, matching the observed convention.
        total=offset+16+len(comp)-truncate
        header=b"\x01\x10\x01WESYS"+(total-16).to_bytes(4,"big")+len(decoded).to_bytes(4,"big")
        raw=b"P"*offset+header+comp[:-truncate or None]
        inv={"files":[{"basename":"face_normal.dds","path":"sample/face_normal.dds","segments":[{"header_offset":offset}]}]}
        with zipfile.ZipFile(path,"w") as z:
            z.writestr("dt-cpk-wesys-segment-inventory.json",json.dumps(inv))
            z.writestr("extracted/sample/face_normal.dds",raw)
        self.addCleanup(path.unlink,missing_ok=True); return path

    def test_nonzero_offset_delta_equals_offset(self):
        row=inspect_archive(self.archive(4096))["rows"][0]
        self.assertTrue(row["declared_field_equals_file_minus_16"])
        self.assertEqual(row["field_minus_physical_payload"],4096)
        self.assertTrue(row["field_delta_equals_header_offset"])
        self.assertTrue(row["zlib_eof"])

    def test_zero_offset_payload_length_matches_field(self):
        row=inspect_archive(self.archive(0))["rows"][0]
        self.assertEqual(row["field_minus_physical_payload"],0)
        self.assertTrue(row["zlib_eof"])

    def test_8192_offset_delta_equals_offset(self):
        row=inspect_archive(self.archive(8192))["rows"][0]
        self.assertEqual(row["field_minus_physical_payload"],8192)

    def test_truncated_stream_is_not_eof(self):
        row=inspect_archive(self.archive(4096,truncate=3))["rows"][0]
        self.assertFalse(row["zlib_eof"])

if __name__=="__main__": unittest.main()
