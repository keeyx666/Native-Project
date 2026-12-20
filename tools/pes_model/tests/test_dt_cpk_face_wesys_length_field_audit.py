import json, tempfile, unittest, zipfile, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_wesys_length_field_audit import audit

class WesysLengthFieldTests(unittest.TestCase):
    def make_zip(self, offset=4096, corrupt_header=False, declared_delta=0):
        payload = b"\x78\xda" + b"X" * 80
        declared = offset + len(payload) + declared_delta
        header = b"\x01\x10\x01WESYS" + declared.to_bytes(4, "big") + (11088).to_bytes(4, "big")
        if corrupt_header: header = b"BADMAGIC" + header[8:]
        data = b"P" * offset + header + payload
        item = {"path":"cpk_001/common/character0/model/character/face/real/1080/face_normal.dds",
                "segments":[{"header_offset":offset,"segment_status":"incomplete_stream","zlib_eof":False,"actual_decoded_bytes":1}]}
        tmp=tempfile.NamedTemporaryFile(suffix=".zip",delete=False);tmp.close();p=Path(tmp.name)
        with zipfile.ZipFile(p,"w") as z:
            z.writestr("dt-cpk-dds-payload-validation.json",json.dumps({"files":[item]}))
            z.writestr("extracted/"+item["path"],data)
        self.addCleanup(p.unlink,missing_ok=True)
        return p

    def test_nonzero_offset_declared_size_includes_prefix(self):
        row=audit(self.make_zip())["segments"][0]
        self.assertTrue(row["header_signature_valid"])
        self.assertTrue(row["declared_equals_file_minus_header"])
        self.assertTrue(row["declared_minus_available_equals_header_offset"])
        self.assertEqual(row["available_stream_bytes"],82)

    def test_zero_offset_has_no_prefix_deficit(self):
        row=audit(self.make_zip(offset=0))["segments"][0]
        self.assertEqual(row["declared_compressed_bytes"],row["available_stream_bytes"])
        self.assertTrue(row["declared_minus_available_equals_header_offset"])

    def test_bad_header_signature_fails_header_gate(self):
        self.assertFalse(audit(self.make_zip(corrupt_header=True))["all_headers_valid"])

    def test_wrong_declared_length_fails_relation_gate(self):
        self.assertFalse(audit(self.make_zip(declared_delta=1))["all_size_relations_hold"])

    def test_stream_must_start_with_zlib_signature(self):
        p=self.make_zip()
        with zipfile.ZipFile(p) as z: item=json.loads(z.read("dt-cpk-dds-payload-validation.json"))
        path="extracted/cpk_001/common/character0/model/character/face/real/1080/face_normal.dds"
        with zipfile.ZipFile(p,"w") as z:
            z.writestr("dt-cpk-dds-payload-validation.json",json.dumps(item))
            z.writestr(path,b"P"*4096+b"\x01\x10\x01WESYS"+(4192).to_bytes(4,"big")+(11088).to_bytes(4,"big")+b"NO"+b"X"*80)
        self.assertFalse(audit(p)["all_streams_start_with_zlib"])

if __name__=="__main__": unittest.main()
