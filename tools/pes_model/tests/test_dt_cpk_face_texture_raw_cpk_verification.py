import hashlib, json, tempfile, unittest, zipfile
from pathlib import Path
from tools.pes_model.dt_cpk_face_texture_raw_cpk_verification import audit_archive

class RawCpkTextureVerificationTests(unittest.TestCase):
    def make_archive(self, *, wrong_cpk_hash=False, wrong_offset=False, wrong_payload=False, omit_source=False, omit_extracted=False):
        temp = tempfile.NamedTemporaryFile(suffix=".zip", delete=False)
        temp.close()
        path = Path(temp.name)
        raw_cpk = b"CPK " + b"\x00" * 12 + b"TEXTURE_BYTES"
        offset = 16
        payload = b"TEXTURE_BYTES"
        extracted = b"altered" if wrong_payload else payload
        source_hash = hashlib.sha256(raw_cpk + (b"!" if wrong_cpk_hash else b"")).hexdigest()
        entry = {
            "family": "face_normal.dds", "source_cpk": "cpk_004.cpk",
            "source_cpk_sha256": source_hash, "file_offset": len(raw_cpk) + 2 if wrong_offset else offset,
            "file_size": len(payload), "extracted_path": "cpk_004/face_normal.dds",
            "extracted_sha256": hashlib.sha256(extracted).hexdigest(),
        }
        with zipfile.ZipFile(path, "w") as zf:
            zf.writestr("dt-cpk-face-asset-entry-byte-audit.json", json.dumps({"entries": [entry]}))
            if not omit_source:
                zf.writestr("nested-cpk-source/cpk_004.cpk", raw_cpk)
            if not omit_extracted:
                zf.writestr("extracted/cpk_004/face_normal.dds", extracted)
        self.addCleanup(path.unlink, missing_ok=True)
        return path

    def test_exact_raw_source_bytes_pass(self):
        self.assertTrue(audit_archive(self.make_archive())["all_checks_pass"])

    def test_wrong_source_hash_fails(self):
        self.assertFalse(audit_archive(self.make_archive(wrong_cpk_hash=True))["all_checks_pass"])

    def test_out_of_bounds_offset_fails(self):
        self.assertFalse(audit_archive(self.make_archive(wrong_offset=True))["all_checks_pass"])

    def test_different_extracted_payload_fails(self):
        self.assertFalse(audit_archive(self.make_archive(wrong_payload=True))["all_checks_pass"])

    def test_missing_raw_cpk_fails(self):
        self.assertFalse(audit_archive(self.make_archive(omit_source=True))["all_checks_pass"])

    def test_missing_extracted_member_fails(self):
        self.assertFalse(audit_archive(self.make_archive(omit_extracted=True))["all_checks_pass"])

if __name__ == "__main__":
    unittest.main()
