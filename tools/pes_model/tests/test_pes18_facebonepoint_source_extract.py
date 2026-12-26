import unittest

from tools.pes_model.pes18_facebonepoint_source_extract import (
    TARGET_DECODED_BYTES, TARGET_FILE_OFFSET, TARGET_PATH, TARGET_STORED_BYTES,
    TARGET_ENTRY_ID, FaceBonePointExtractError, exact_facebonepoint_entry,
)


class FaceBonePointSourceExtractTests(unittest.TestCase):
    def setUp(self):
        self.entry = {
            "path": TARGET_PATH,
            "id": TARGET_ENTRY_ID,
            "file_offset": TARGET_FILE_OFFSET,
            "file_size": TARGET_STORED_BYTES,
            "extract_size": TARGET_DECODED_BYTES,
        }

    def test_accepts_exact_pinned_inventory_entry(self):
        self.assertEqual(exact_facebonepoint_entry([self.entry]), self.entry)

    def test_rejects_missing_target(self):
        with self.assertRaisesRegex(FaceBonePointExtractError, "found 0"):
            exact_facebonepoint_entry([])

    def test_rejects_duplicate_target(self):
        with self.assertRaisesRegex(FaceBonePointExtractError, "found 2"):
            exact_facebonepoint_entry([self.entry, dict(self.entry)])

    def test_rejects_wrong_entry_id(self):
        row = dict(self.entry, id=TARGET_ENTRY_ID + 1)
        with self.assertRaisesRegex(FaceBonePointExtractError, "id differs"):
            exact_facebonepoint_entry([row])

    def test_rejects_changed_offset(self):
        row = dict(self.entry, file_offset=TARGET_FILE_OFFSET + 1)
        with self.assertRaisesRegex(FaceBonePointExtractError, "file_offset differs"):
            exact_facebonepoint_entry([row])

    def test_rejects_stored_size_mismatch(self):
        row = dict(self.entry, file_size=TARGET_STORED_BYTES - 1)
        with self.assertRaisesRegex(FaceBonePointExtractError, "file_size differs"):
            exact_facebonepoint_entry([row])

    def test_rejects_decoded_size_mismatch(self):
        row = dict(self.entry, extract_size=TARGET_DECODED_BYTES + 1)
        with self.assertRaisesRegex(FaceBonePointExtractError, "extract_size differs"):
            exact_facebonepoint_entry([row])


if __name__ == "__main__":
    unittest.main()
