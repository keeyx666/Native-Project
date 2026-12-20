import hashlib, json, tempfile, unittest, zipfile
from pathlib import Path
from tools.pes_model.dt_cpk_face_texture_source_consistency_audit import audit_archive

class TextureSourceConsistencyTests(unittest.TestCase):
    def make_archive(self, payload=b"DDS payload", source_confirmed=True, file_size=None):
        temp = tempfile.NamedTemporaryFile(suffix=".zip", delete=False)
        temp.close()
        path = Path(temp.name)
        extracted_path = "cpk_004/common/character0/model/character/face/real/1080/face_normal.dds"
        entry = {
            "source_cpk": "cpk_004.cpk", "family": "face_normal.dds",
            "entry_path": "common/character0/model/character/face/real/1080/face_normal.dds",
            "extracted_path": extracted_path, "file_size": len(payload) if file_size is None else file_size,
            "extract_size": len(payload), "extracted_size": len(payload),
            "extracted_sha256": hashlib.sha256(payload).hexdigest(),
            "status": "exact_source_bytes_confirmed" if source_confirmed else "unconfirmed",
            "matching_offset_bases": ["file_offset_from_cpk_start"] if source_confirmed else [],
        }
        with zipfile.ZipFile(path, "w") as zf:
            zf.writestr("dt-cpk-face-asset-entry-byte-audit.json", json.dumps({"entries": [entry]}))
            zf.writestr("extracted/" + extracted_path, payload)
        self.addCleanup(path.unlink, missing_ok=True)
        return path

    def test_exact_entry_bytes_pass(self):
        result = audit_archive(self.make_archive())
        self.assertTrue(result["all_checks_pass"])
        self.assertEqual(result["target_entry_count"], 1)

    def test_size_mismatch_fails(self):
        self.assertFalse(audit_archive(self.make_archive(file_size=999))["all_checks_pass"])

    def test_source_range_unconfirmed_fails(self):
        self.assertFalse(audit_archive(self.make_archive(source_confirmed=False))["all_checks_pass"])

    def test_hash_mismatch_fails(self):
        path = self.make_archive()
        with zipfile.ZipFile(path) as src:
            audit = json.loads(src.read("dt-cpk-face-asset-entry-byte-audit.json"))
        with zipfile.ZipFile(path, "w") as dst:
            dst.writestr("dt-cpk-face-asset-entry-byte-audit.json", json.dumps(audit))
            dst.writestr("extracted/cpk_004/common/character0/model/character/face/real/1080/face_normal.dds", b"different")
        self.assertFalse(audit_archive(path)["all_checks_pass"])

    def test_missing_extracted_entry_fails(self):
        path = self.make_archive()
        with zipfile.ZipFile(path) as src:
            audit = json.loads(src.read("dt-cpk-face-asset-entry-byte-audit.json"))
        with zipfile.ZipFile(path, "w") as dst:
            dst.writestr("dt-cpk-face-asset-entry-byte-audit.json", json.dumps(audit))
        result = audit_archive(path)
        self.assertFalse(result["all_checks_pass"])
        self.assertEqual(result["family_summaries"]["face_normal.dds"]["read_errors"], {"missing_extracted_entry": 1})

if __name__ == "__main__":
    unittest.main()
