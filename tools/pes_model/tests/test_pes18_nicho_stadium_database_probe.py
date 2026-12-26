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

    def test_selects_unique_wesys_valid_aligned_base_when_content_follows_toc(self):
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
            "ContentOffset": 0x26800,
            "TocOffset": 0x8000,
            "EnableFileCrc": 0,
        }
        row = {
            "file_offset": 0x26000,
            "file_size": len(wrapper),
            "extract_size": len(wrapper),
            "crc": None,
        }
        observed = []

        def read_at(offset, size):
            observed.append((offset, size))
            if offset == 0x26800:
                return wrapper
            return b"not-wesys".ljust(size, b"!")

        result = decode_selected_entry(read_at, 0x30000, header, row)
        self.assertEqual(result["offset_basis"], "cri_cpk_aligned_base_plus_file_offset")
        self.assertEqual(result["absolute_offset"], 0x26800)
        self.assertEqual(result["decoded_sha256"], hashlib.sha256(decoded).hexdigest())
        self.assertTrue(result["wesys"]["is_wesys"])
        self.assertFalse(result["crc"]["enabled"])
        self.assertIn((0x26800, len(wrapper)), observed)

    def test_skips_malformed_wesys_candidate_and_tries_next_offset(self):
        import hashlib
        import struct
        import zlib
        from unittest.mock import patch

        decoded = b"verified stadium database payload"
        compressed = zlib.compress(decoded)
        valid_wrapper = (
            bytes.fromhex("011081")
            + b"WESYS"
            + struct.pack(">II", len(compressed), len(decoded))
            + compressed
        )
        malformed_wrapper = (
            bytes.fromhex("011081")
            + b"WESYS"
            + struct.pack(">II", 0xB2230000, 32)
            + b"bad-wesys"
        )
        header = {
            "ContentOffset": 0x26800,
            "TocOffset": 0x8000,
            "EnableFileCrc": 0,
        }
        row = {
            "file_offset": 0x26000,
            "file_size": 32,
            "extract_size": 32,
            "crc": None,
        }
        bad_stored = b"bad-offset".ljust(32, b"!")
        good_stored = b"good-offset".ljust(32, b"!")
        other_stored = b"other-offset".ljust(32, b"!")

        def read_at(offset, size):
            if offset == 0x26800:
                return bad_stored[:size]
            if offset == 0x2E000:
                return good_stored[:size]
            return other_stored[:size]

        def fake_cpk_decode(stored, **_kwargs):
            if stored == bad_stored:
                return malformed_wrapper, "test-cpk"
            if stored == good_stored:
                return valid_wrapper, "test-cpk"
            raise ValueError("synthetic CPK candidate rejected")

        with patch(
            "tools.pes_model.pes18_nicho_stadium_database_probe.extract_cpk_payload",
            side_effect=fake_cpk_decode,
        ):
            result = decode_selected_entry(read_at, 0x50000, header, row)

        self.assertEqual(result["absolute_offset"], 0x2E000)
        self.assertEqual(result["offset_basis"], "cri_cpk_unaligned_base_plus_file_offset")
        self.assertEqual(result["decoded_sha256"], hashlib.sha256(decoded).hexdigest())
        statuses = [item["status"] for item in result["offset_candidate_checks"]]
        self.assertEqual(statuses[0], "wesys_decode_rejected")
        self.assertIn("valid_wesys_database_payload", statuses)
        self.assertGreaterEqual(statuses.count("cpk_decode_rejected"), 1)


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
        header = {"ContentOffset": 0, "TocOffset": 128}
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
