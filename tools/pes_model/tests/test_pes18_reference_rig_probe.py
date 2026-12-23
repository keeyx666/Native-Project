import tempfile
import unittest
import zipfile
from pathlib import Path

from tools.pes_model.pes18_reference_rig_probe import (
    _printable_ascii,
    _printable_utf16le,
    probe_reference_zip,
)


class ReferenceRigProbeTests(unittest.TestCase):
    def make_zip(self, members):
        temp = tempfile.NamedTemporaryFile(suffix=".zip", delete=False)
        temp.close()
        path = Path(temp.name)
        with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
            for name, payload in members:
                archive.writestr(name, payload)
        self.addCleanup(lambda: path.unlink(missing_ok=True))
        return path

    def test_skeleton_string_scanner_finds_ascii_and_utf16_names(self):
        ascii_names = _printable_ascii(b"\x00sk_chest\x00sk_head\x00")
        utf16_names = _printable_utf16le("sk_belly\x00sk_neck".encode("utf-16le"))
        self.assertIn("sk_chest", ascii_names)
        self.assertIn("sk_head", ascii_names)
        self.assertIn("sk_belly", utf16_names)
        self.assertIn("sk_neck", utf16_names)

    def test_reports_reference_archive_role_and_does_not_claim_production_readiness(self):
        path = self.make_zip([
            ("body.skl", b"SKL\x00sk_belly\x00sk_chest\x00"),
            ("face.skl", b"SKL\x00sk_head\x00"),
            ("readme.txt", b"ignored"),
        ])
        report = probe_reference_zip(path)
        self.assertEqual("verified", report["zip_crc"])
        self.assertEqual(2, report["skeleton_total"])
        self.assertEqual(0, report["fmdl_total"])
        self.assertFalse(report["production_asset_copy_performed"])
        self.assertIn("technical-reference-only", report["archive_role"])
        self.assertEqual([], report["errors"])

    def test_rejects_zip_path_traversal(self):
        path = self.make_zip([("../escape.skl", b"SKL")])
        with self.assertRaisesRegex(ValueError, "unsafe reference ZIP member path"):
            probe_reference_zip(path)

    def test_rejects_duplicate_normalized_member_names(self):
        path = self.make_zip([("body.skl", b"one"), ("body.skl", b"two")])
        with self.assertRaisesRegex(ValueError, "duplicate reference ZIP member"):
            probe_reference_zip(path)

    def test_enforces_per_file_and_total_uncompressed_budgets(self):
        path = self.make_zip([("body.skl", b"x" * 12), ("face.skl", b"y" * 12)])
        with self.assertRaisesRegex(ValueError, "size is outside limits"):
            probe_reference_zip(path, max_single_bytes=8)
        with self.assertRaisesRegex(ValueError, "budget exceeded"):
            probe_reference_zip(path, max_single_bytes=16, max_total_bytes=16)

    def test_reports_invalid_fmdl_without_emitting_raw_payload(self):
        path = self.make_zip([("invalid.fmdl", b"not-a-valid-fmdl")])
        report = probe_reference_zip(path)
        self.assertEqual(1, report["fmdl_total"])
        self.assertEqual(0, report["fmdl_parsed"])
        self.assertEqual("invalid.fmdl", report["errors"][0]["file"])
        self.assertNotIn("raw_payload", report["errors"][0])


if __name__ == "__main__":
    unittest.main()
