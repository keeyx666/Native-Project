import io
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

from tools.pes_model.pes18_mini_patch_dpfilelist_probe import (
    DpFileListProbeError,
    classify_payload_prefix,
    extract_dpfilelist_bytes,
    inspect_dpfilelist_bytes,
    probe_zip_member_prefixes,
)


def make_zip(member: bytes) -> bytes:
    target = io.BytesIO()
    with zipfile.ZipFile(target, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("PATCH/DpFileList.bin", member)
    return target.getvalue()


class MiniPatchDpFileListProbeTests(unittest.TestCase):
    def test_extracts_exact_member_with_zip_crc_verification(self):
        payload = b"PATCH\x00dt80_100U_x36\x00face\x00kit\x00"
        data, metadata = extract_dpfilelist_bytes(io.BytesIO(make_zip(payload)))
        self.assertEqual(data, payload)
        self.assertTrue(metadata["zip_crc32_verified"])
        self.assertEqual(metadata["file_size"], len(payload))

    def test_unwraps_stfs_container_and_reads_inner_dpfilelist_with_block_hashes(self):
        inner_payload = b"dt80_100U_x36.cpk\\x00eface.cpk\\x00"
        outer_stfs = b"CON " + bytes(256)
        data = make_zip(outer_stfs)
        observed = {}

        class FakeStfsPackage:
            def __init__(self, path):
                observed["source_bytes"] = Path(path).read_bytes()
                self.magic = "CON "
                self.title_id = 0x4A3007D3
                self.content_type = 1
                self.layout = "persistent"
                self.display_name = "PES18 DpFileList"
                self.entries = [{
                    "name": "DpFileList.bin",
                    "directory": False,
                    "size": len(inner_payload),
                }]

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

            def read_entry_range(self, entry, offset, length):
                self.assert_range = (offset, length)
                return inner_payload[offset:offset + length]

        with patch(
            "tools.pes_model.stfs_cpk_audit.StfsPackage",
            FakeStfsPackage,
        ):
            payload, metadata = extract_dpfilelist_bytes(
                io.BytesIO(data)
            )

        self.assertEqual(payload, inner_payload)
        self.assertEqual(metadata["outer_wrapper_type"], "xbox_360_stfs")
        self.assertEqual(metadata["stfs_title_id"], "0x4A3007D3")
        self.assertTrue(metadata["inner_stfs_block_hashes_verified"])
        self.assertEqual(metadata["inner_member_sha256"], __import__("hashlib").sha256(inner_payload).hexdigest())
        self.assertEqual(observed["source_bytes"], outer_stfs)

    def test_rejects_member_over_size_limit(self):
        payload = b"x" * 32
        with self.assertRaisesRegex(DpFileListProbeError, "outside"):
            extract_dpfilelist_bytes(
                io.BytesIO(make_zip(payload)), max_bytes=16
            )

    def test_classifies_known_container_and_asset_signatures(self):
        cases = [
            (b"CON " + bytes(16), "xbox_stfs_container"),
            (b"LIVE" + bytes(16), "xbox_stfs_container"),
            (b"CPK " + bytes(16), "cri_cpk"),
            (b"\x01\x10\x00WESYS" + bytes(16), "wesys_wrapper"),
            (b"CRILAYLA" + bytes(16), "crilayla_payload"),
            (b"MODEL" + bytes(16), "fox_engine_model"),
            (b"FMDL" + bytes(16), "fox_engine_fmdl"),
            (b"DDS " + bytes(16), "directdraw_surface"),
            (bytes.fromhex("504b0304") + bytes(16), "zip_archive"),
            (b"Rar!" + bytes(16), "rar_archive"),
        ]
        for prefix, expected in cases:
            with self.subTest(expected=expected):
                self.assertEqual(classify_payload_prefix(prefix), expected)
        self.assertEqual(classify_payload_prefix(b"unknown"), "unknown")

    def test_prefix_inventory_reads_only_sample_and_does_not_claim_full_crc(self):
        archive = io.BytesIO()
        with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as z:
            z.writestr("PATCH/face", b"CPK " + b"x" * 5000)
            z.writestr("PATCH/kit", b"WESYS" + b"y" * 5000)
        archive.seek(0)
        result = probe_zip_member_prefixes(
            archive, prefix_bytes=16, excluded_members={"PATCH/DpFileList.bin"}
        )
        self.assertEqual(result["member_count"], 2)
        rows = {row["path"]: row for row in result["members"]}
        self.assertEqual(rows["PATCH/face"]["payload_signature_candidate"], "cri_cpk")
        self.assertEqual(rows["PATCH/kit"]["sampled_bytes"], 16)
        self.assertFalse(rows["PATCH/face"]["full_member_crc_verified"])

    def test_reports_asset_path_string_candidates(self):
        payload = (
            b"PATCH/dt80_100U_x36.cpk\x00"
            b"PATCH/face/PlayerFace.bin\x00"
            b"PATCH/kit/kitserver.dat\x00"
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
