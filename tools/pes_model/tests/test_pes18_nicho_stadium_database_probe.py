import unittest

from tools.pes_model.pes18_nicho_stadium_database_probe import (
    StadiumDatabaseProbeError,
    TARGET_PATHS,
    decode_selected_entry,
    select_target_rows,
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

    def test_uses_only_spec_defined_cpk_content_offset_interpretation(self):
        payload = b"stadium"
        header = {"ContentOffset": 100, "TocOffset": 1000, "EnableFileCrc": 0}
        row = {"file_offset": 0, "file_size": len(payload), "extract_size": len(payload), "crc": None}
        observed = []

        def read_at(offset, size):
            observed.append((offset, size))
            return payload[offset - 100:offset - 100 + size]

        result = decode_selected_entry(read_at, 2000, header, row)
        self.assertEqual(observed, [(100, len(payload))])
        self.assertEqual(result["decoded_sha256"], __import__("hashlib").sha256(payload).hexdigest())
        self.assertEqual(result["offset_basis"], "content_offset_plus_file_offset")
        self.assertFalse(result["crc"]["enabled"])


if __name__ == "__main__":
    unittest.main()
