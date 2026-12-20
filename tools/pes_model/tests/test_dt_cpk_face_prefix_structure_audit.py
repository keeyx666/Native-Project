import json, tempfile, unittest, zipfile
from pathlib import Path
from tools.pes_model.dt_cpk_face_prefix_structure_audit import audit

class PrefixStructureAuditTests(unittest.TestCase):
    def fixture(self,root,mismatch=False):
        cpk=bytearray(b"R"*9000); member=b"A"*32+b"\x01\x10\x01WESYS"+b"B"*16
        cpk[2048:2048+len(member)]=member; extracted=b"X"+member[1:] if mismatch else member
        entries=[{"source_cpk":"one.cpk","family":"face_normal.dds","entry_path":"face_normal.dds","file_offset":2048,"file_size":len(member),"extracted_path":"one/face_normal.dds"}]
        inventory=[{"path":"one/face_normal.dds","leading_region":{"length":32,"shannon_entropy_bits_per_byte":1.0,"distinct_byte_values":1}}]
        path=root/"fixture.zip"
        with zipfile.ZipFile(path,"w") as z:
            z.writestr("nested-cpk-source/one.cpk",bytes(cpk));z.writestr("extracted/one/face_normal.dds",extracted)
            z.writestr("dt-cpk-face-asset-entry-byte-audit.json",json.dumps({"entries":entries}))
            z.writestr("dt-cpk-wesys-region-inventory.json",json.dumps({"files":inventory}))
        return path
    def test_prefix_and_raw_entry_verified(self):
        with tempfile.TemporaryDirectory() as td:
            result=audit(self.fixture(Path(td)))
        self.assertTrue(result["all_raw_cpk_entries_match_extracted"]);self.assertEqual(result["prefix_count"],1)
        self.assertEqual(result["rows"][0]["prefix_length"],32)
    def test_raw_mismatch_rejected(self):
        with tempfile.TemporaryDirectory() as td:
            with self.assertRaisesRegex(ValueError,"differs from extracted"):audit(self.fixture(Path(td),True))
    def test_missing_prefix_is_not_invented(self):
        with tempfile.TemporaryDirectory() as td:
            path=self.fixture(Path(td))
            with zipfile.ZipFile(path) as z: files={n:z.read(n) for n in z.namelist()}
            inv=json.loads(files["dt-cpk-wesys-region-inventory.json"]);inv["files"][0].pop("leading_region")
            files["dt-cpk-wesys-region-inventory.json"]=json.dumps(inv).encode()
            with zipfile.ZipFile(path,"w") as z:
                for n,d in files.items():z.writestr(n,d)
            result=audit(path)
        self.assertEqual(result["prefix_count"],0)
    def test_out_of_bounds_rejected(self):
        with tempfile.TemporaryDirectory() as td:
            path=self.fixture(Path(td))
            with zipfile.ZipFile(path) as z: files={n:z.read(n) for n in z.namelist()}
            doc=json.loads(files["dt-cpk-face-asset-entry-byte-audit.json"]);doc["entries"][0]["file_offset"]=8999
            files["dt-cpk-face-asset-entry-byte-audit.json"]=json.dumps(doc).encode()
            with zipfile.ZipFile(path,"w") as z:
                for n,d in files.items():z.writestr(n,d)
            with self.assertRaisesRegex(ValueError,"out of bounds"):audit(path)

if __name__=="__main__":unittest.main()
