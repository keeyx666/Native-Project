import io
import unittest
import zipfile
from unittest.mock import patch

from tools.pes_model.pes18_release_zip_metadata_inventory import (
    HttpRangeReader,
    RangeReadError,
    inspect_zip_file,
    summarize_member_names,
)


class FakeResponse:
    def __init__(self, payload, content_range, status=206):
        self.payload = payload
        self.status = status
        self.headers = {"Content-Range": content_range}

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, tb):
        return False

    def read(self):
        return self.payload

    def getcode(self):
        return self.status


class ReleaseZipMetadataInventoryTests(unittest.TestCase):
    def test_summarizes_nested_dt10_and_database_paths(self):
        report = summarize_member_names([
            "patch/data/dt10_x36.cpk",
            "common/etc/pesdb/Player.bin",
            "common/etc/pesdb/PlayerAssignment.bin",
            "common/etc/pesdb/Team.bin",
            "common/character0/model/character/appearance/PlayerAppearance.bin",
            "model/player.bin.bak",
            "sound/player.acb",
        ])

        self.assertEqual(report["cpk_members"], ["patch/data/dt10_x36.cpk"])
        self.assertEqual(report["dt10_cpk_candidates"], ["patch/data/dt10_x36.cpk"])
        self.assertEqual(report["database_path_candidate_count"], 4)
        self.assertIn("common/etc/pesdb/PlayerAssignment.bin", report["database_path_candidates"])
        self.assertNotIn("model/player.bin.bak", report["database_path_candidates"])

    def test_inspects_zip_central_directory_without_extracting_members(self):
        source = io.BytesIO()
        with zipfile.ZipFile(source, "w", compression=zipfile.ZIP_DEFLATED) as archive:
            archive.writestr("nested/dt10_x36.cpk", b"CPK payload is not fetched")
            archive.writestr("common/etc/pesdb/Player.bin", b"not extracted")
            archive.writestr("readme.txt", b"metadata only")
        source.seek(0)

        report = inspect_zip_file(source)

        self.assertEqual(report["member_count"], 3)
        self.assertEqual(
            report["member_paths"],
            ["common/etc/pesdb/Player.bin", "nested/dt10_x36.cpk", "readme.txt"],
        )
        self.assertEqual(
            report["member_extension_counts"],
            {".bin": 1, ".cpk": 1, ".txt": 1},
        )
        self.assertEqual(report["cpk_members"], ["nested/dt10_x36.cpk"])
        self.assertEqual(
            report["database_path_candidates"],
            ["common/etc/pesdb/Player.bin"],
        )
        self.assertEqual(report["cpk_member_metadata"][0]["file_size"], len(b"CPK payload is not fetched"))
        self.assertEqual(report["cpk_member_metadata"][0]["compression_method"], zipfile.ZIP_DEFLATED)
        self.assertEqual(
            report["member_metadata"][0]["path"],
            "nested/dt10_x36.cpk",
        )
        self.assertEqual(
            report["member_metadata"][0]["crc32"],
            f"{zipfile.crc32(b'CPK payload is not fetched'):08x}",
        )
        self.assertEqual(report["cpk_deflated_member_count"], 1)
        self.assertEqual(report["cpk_stored_member_count"], 0)

    def test_range_reader_requests_only_the_requested_byte_window(self):
        data = b"0123456789"
        calls = []

        def fake_urlopen(request, timeout):
            requested = request.get_header("Range")
            start_text, end_text = requested.removeprefix("bytes=").split("-")
            start, end = int(start_text), int(end_text)
            calls.append((start, end, timeout))
            return FakeResponse(
                data[start:end + 1],
                f"bytes {start}-{end}/{len(data)}",
            )

        reader = HttpRangeReader(
            "https://github.com/keeyx666/Native-Project/releases/download/tag/file.zip",
            len(data),
        )
        with patch(
            "tools.pes_model.pes18_release_zip_metadata_inventory.urlopen",
            side_effect=fake_urlopen,
        ):
            reader.seek(3)
            self.assertEqual(reader.read(4), b"3456")
            reader.seek(0, 2)
            self.assertEqual(reader.read(1), b"")

        self.assertEqual(calls, [(3, 6, 90)])
        self.assertEqual(reader.bytes_requested, 4)
        self.assertEqual(reader.request_count, 1)

    def test_rejects_server_that_ignores_range_instead_of_downloading_whole_asset(self):
        def fake_urlopen(request, timeout):
            return FakeResponse(b"whole file", "bytes 0-9/10", status=200)

        reader = HttpRangeReader(
            "https://github.com/keeyx666/Native-Project/releases/download/tag/file.zip",
            10,
        )
        with patch(
            "tools.pes_model.pes18_release_zip_metadata_inventory.urlopen",
            side_effect=fake_urlopen,
        ):
            with self.assertRaisesRegex(RangeReadError, "full download refused"):
                reader.read(2)


if __name__ == "__main__":
    unittest.main()
