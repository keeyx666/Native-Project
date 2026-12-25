import io
import unittest
import zipfile

from tools.pes_model.pes18_mini_patch_dpfilelist_probe import (
    DpFileListProbeError,
    extract_dpfilelist_bytes,
    inspect_dpfilelist_bytes,
)


def make_zip(member: bytes) -> bytes:
    target = io.BytesIO()
    with zipfile.ZipFile(target, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("PATCH/DpFileList.bin", member)
    return target.getvalue()


class MiniPatchDpFileListProbeTests(unittest.TestCase):
    def test_extracts_exact_member_with_zip_crc_verification(self):
        payload = b"PATCH\\x00dt80_100U_x36\\x00face\\x00kit\\x00"
        data, metadata = extract_dpfilelist_bytes(io.BytesIO(make_zip(payload)))
        self.assertEqual(data, payload)
        self.assertTrue(metadata["zip_crc32_verified"])
        self.assertEqual(metadata["file_size"], len(payload))

    def test_rejects_member_over_size_limit(self):
        payload = b"x" * 32
        with self.assertRaisesRegex(DpFileListProbeError, "outside"):
            extract_dpfilelist_bytes(
                io.BytesIO(make_zip(payload)), max_bytes=16
            )

    def test_reports_asset_path_string_candidates(self):
        payload = (
            b"PATCH/dt80_100U_x36.cpk\\x00"
            b"PATCH/face/PlayerFace.bin\\x00"
            b"PATCH/kit/kitserver.dat\\x00"
        )
        metadata = {
            "member": "PATCH/DpFileList.bin",
            "file_size": len(payload),
            "zip_crc32_verified": True,
        }
        report = inspect_dpfilelist_bytes(payload, metadata)
        self.assertIn("PATCH/dt80_100U_x36.cpk", report["path_or_asset_string_candidates"])
        self.assertIn("PATCH/face/PlayerFace.bin", report["path_or_asset_string_candidates"])


if __name__ == "__main__":
    unittest.main()
