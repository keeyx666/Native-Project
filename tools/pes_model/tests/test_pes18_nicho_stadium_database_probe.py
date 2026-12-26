import unittest

from tools.pes_model.pes18_nicho_stadium_database_probe import (
    StadiumDatabaseProbeError,
    TARGET_PATHS,
    decode_selected_entry,
    select_target_rows,
    _selected_entry_offset_candidates,
)


class NichoStadiumDatabaseProbeTests(unittest.TestCase):
    def test_selects_exact_four_named_stadium_database_rows(self):
        rows = [
            {"path": path, "file_offset": index * 4096, "file_size": 128 + index, "extract_size": 128 + index}
            for index, path in enumerate(TARGET_PATHS)
        ]
        selected = select_target_rows(rows)
        self.assertEqual([path for path, _row in selected], list(TARGET_PATHS))

    def test_rejects_missing_or_duplicate_toc_paths(self):
        rows = [
            {"path": path, "file_offset": 0, "file_size": 32, "extract_size": 32}
            for path in TARGET_PATHS[:-1]
        ]
        with self.assertRaisesRegex(StadiumDatabaseProbeError, "found 0"):
            select_target_rows(rows)
        rows.append({
            "path": TARGET_PATHS[0], "file_offset": 0, "file_size": 32, "extract_size": 32
        })
        with self.assertRaisesRegex(StadiumDatabaseProbeError, "found 2"):
            select_target_rows(rows)

    def test_rejects_selected_entries_over_size_cap(self):
        rows = [
            {"path": path, "file_offset": 0, "file_size": 32, "extract_size": 32}
            for path in TARGET_PATHS
        ]
        rows[-1]["file_size"] = 5 * 1024 * 1024
        with self.assertRaisesRegex(StadiumDatabaseProbeError, "exceeds 4 MiB"):
            select_target_rows(rows)

    def test_selects_unique_wesys_valid_content_relative_offset_when_content_follows_toc(self):
        import hashlib
        import struct
        import zlib

        decoded = b"stadium-db-table" * 8
        compressed = zlib.compress(decoded)
        wrapper = (
            bytes.fromhex("011081")
            + b"WESYS"
            + struct.pack(">II", len(compressed), len(decoded))
            + compressed
        )
        header = {
            "ContentOffset": 1000,
            "TocOffset": 128,
            "EnableFileCrc": 0,
        }
        row = {
            "file_offset": 64,
            "file_size": len(wrapper),
            "extract_size": len(wrapper),
            "crc": None,
        }
        observed = []

        def read_at(offset, size):
            observed.append((offset, size))
            if offset == 1064:
                return wrapper
            return b"not-wesys".ljust(size, b"!")

        result = decode_selected_entry(read_at, 4096, header, row)
        self.assertEqual(result["offset_basis"], "content_offset_plus_file_offset")
        self.assertEqual(result["absolute_offset"], 1064)
        self.assertEqual(result["decoded_sha256"], hashlib.sha256(decoded).hexdigest())
        self.assertEqual(result["wesys"]["format"], "wesys_zlib")
        self.assertFalse(result["crc"]["enabled"])
        self.assertEqual(len(result["offset_candidate_checks"]), 2)
        self.assertIn((1064, len(wrapper)), observed)

    def test_rejects_ambiguous_multiple_wesys_valid_offsets(self):
        import struct
        import zlib

        decoded = b"database" * 16
        compressed = zlib.compress(decoded)
        wrapper = (
            bytes.fromhex("011081")
            + b"WESYS"
            + struct.pack(">II", len(compressed), len(decoded))
            + compressed
        )
        header = {"ContentOffset": 256, "TocOffset": 128, "EnableFileCrc": 0}
        row = {
            "file_offset": 64,
            "file_size": len(wrapper),
            "extract_size": len(wrapper),
            "crc": None,
        }

        def read_at(offset, size):
            return wrapper

        with self.assertRaisesRegex(StadiumDatabaseProbeError, "exactly one offset candidate"):
            decode_selected_entry(read_at, 4096, header, row)

    def test_rejects_offset_ranges_outside_cpk_without_reading(self):
        header = {"ContentOffset": 4000, "TocOffset": 128}
        row = {
            "file_offset": 5000,
            "file_size": 64,
            "extract_size": 64,
            "crc": None,
        }
        with self.assertRaisesRegex(StadiumDatabaseProbeError, "no CPK entry offset interpretation"):
            _selected_entry_offset_candidates(header, row, 4096)




if __name__ == "__main__":
    unittest.main()
