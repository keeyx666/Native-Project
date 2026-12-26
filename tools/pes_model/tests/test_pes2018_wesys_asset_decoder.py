import struct
import tempfile
import unittest
import zlib
from pathlib import Path

from tools.pes_model.pes2018_wesys_asset_decoder import (
    build_manifest,
    decode_wesys_payload,
)


def make_wesys(payload: bytes, *, declared_size=None, trailer=b"", byte_order="big") -> bytes:
    compressed = zlib.compress(payload) + trailer
    size = len(payload) if declared_size is None else declared_size
    return b"\x01\x10\x00WESYS" + struct.pack("<II" if byte_order == "little" else ">II", len(compressed), size) + compressed


class WesysAssetDecoderTests(unittest.TestCase):

    def test_decodes_pes18_little_endian_model_family_wrapper(self):
        payload = b"MODEL" + bytes(range(64))
        decoded, details = decode_wesys_payload(
            make_wesys(payload, byte_order="little")
        )
        self.assertEqual(decoded, payload)
        self.assertEqual(details["status"], "decoded")
        self.assertEqual(details["byte_order"], "little")
        self.assertEqual(details["compressed_size"], len(zlib.compress(payload)))

    def test_manifest_uses_detected_little_endian_uncompressed_size_for_budget(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / "raw"
            output = root / "decoded"
            source.mkdir()
            (source / "01.model").write_bytes(
                make_wesys(b"A" * 10, byte_order="little")
            )
            (source / "02.model").write_bytes(
                make_wesys(b"B" * 10, byte_order="little")
            )
            report = build_manifest(
                source, output, max_decoded_bytes=100,
                max_total_decoded_bytes=15,
            )
            self.assertEqual(report["decoded"], 1)
            self.assertEqual(report["total_decoded_bytes"], 10)
            by_name = {Path(row["source"]).name: row for row in report["entries"]}
            self.assertEqual(by_name["01.model"]["status"], "decoded")
            self.assertEqual(by_name["01.model"]["wesys"]["byte_order"], "little")
            self.assertEqual(by_name["02.model"]["status"], "skipped_total_decoded_budget")
            self.assertEqual(by_name["02.model"]["wesys"]["byte_order"], "little")

    def test_decodes_exact_length_wesys_zlib_payload(self):
        payload = b"face skeleton animation candidate"
        decoded, details = decode_wesys_payload(make_wesys(payload))
        self.assertEqual(decoded, payload)
        self.assertEqual(details["status"], "decoded")
        self.assertEqual(details["actual_uncompressed_size"], len(payload))

    def test_rejects_compressed_size_mismatch(self):
        raw = bytearray(make_wesys(b"payload"))
        struct.pack_into(">I", raw, 8, len(raw))
        decoded, details = decode_wesys_payload(bytes(raw))
        self.assertIsNone(decoded)
        self.assertIn("compressed-size", details["error"])

    def test_rejects_declared_uncompressed_size_mismatch(self):
        decoded, details = decode_wesys_payload(
            make_wesys(b"payload", declared_size=99)
        )
        self.assertIsNone(decoded)
        self.assertIn("declared size", details["error"])

    def test_rejects_output_over_configured_limit(self):
        decoded, details = decode_wesys_payload(
            make_wesys(b"A" * 100), max_output_size=50
        )
        self.assertIsNone(decoded)
        self.assertIn("exceeds", details["error"])

    def test_rejects_trailing_bytes_after_zlib_stream(self):
        decoded, details = decode_wesys_payload(
            make_wesys(b"payload", trailer=b"TAIL")
        )
        self.assertIsNone(decoded)
        self.assertIn("trailing", details["error"])

    def test_non_wesys_payload_is_not_misclassified(self):
        decoded, details = decode_wesys_payload(b"GANI" + bytes(32))
        self.assertIsNone(decoded)
        self.assertEqual(details["status"], "not_wesys")

    def test_build_manifest_enforces_cumulative_decode_budget(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / "raw"
            output = root / "decoded"
            source.mkdir()
            (source / "01.gani").write_bytes(make_wesys(b"A" * 10))
            (source / "02.gani").write_bytes(make_wesys(b"B" * 10))
            report = build_manifest(
                source, output, max_decoded_bytes=100,
                max_total_decoded_bytes=15,
            )
            self.assertEqual(report["decoded"], 1)
            self.assertEqual(report["total_decoded_bytes"], 10)
            by_name = {Path(row["source"]).name: row for row in report["entries"]}
            self.assertEqual(by_name["01.gani"]["status"], "decoded")
            self.assertEqual(
                by_name["02.gani"]["status"], "skipped_total_decoded_budget"
            )

    def test_build_manifest_processes_animation_extensions_with_size_cap(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / "raw"
            output = root / "decoded"
            source.mkdir()
            (source / "face.gani").write_bytes(make_wesys(b"GANI clip payload"))
            (source / "body.mtar").write_bytes(b"MTAR raw evidence")
            report = build_manifest(source, output, max_decoded_bytes=1024)
            self.assertEqual(report["files_seen"], 2)
            self.assertEqual(report["decoded"], 1)
            self.assertTrue((output / "face.gani").is_file())
            by_name = {Path(row["source"]).name: row for row in report["entries"]}
            self.assertEqual(by_name["body.mtar"]["status"], "not_wesys")
            self.assertEqual(by_name["face.gani"]["status"], "decoded")


if __name__ == "__main__":
    unittest.main()
