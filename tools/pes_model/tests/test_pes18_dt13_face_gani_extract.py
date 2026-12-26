import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_dt13_face_gani_extract import (
    FACE_GANI_PINS, FaceGaniExtractError, select_face_gani_entries, write_face_gani,
)

class FaceGaniExtractTests(unittest.TestCase):
    def rows(self):
        return [{"path": path, "file_size": pin["size_bytes"], "extract_size": pin["size_bytes"]}
                for path, pin in FACE_GANI_PINS.items()]

    def test_selects_exact_source_pinned_clips(self):
        selected = select_face_gani_entries(self.rows())
        self.assertEqual(set(selected), set(FACE_GANI_PINS))

    def test_rejects_missing_clip(self):
        with self.assertRaises(FaceGaniExtractError):
            select_face_gani_entries(self.rows()[:-1])

    def test_rejects_wrong_stored_or_expanded_size(self):
        rows = self.rows()
        rows[0]["file_size"] -= 1
        with self.assertRaises(FaceGaniExtractError):
            select_face_gani_entries(rows)
        rows = self.rows()
        rows[0]["extract_size"] -= 1
        with self.assertRaises(FaceGaniExtractError):
            select_face_gani_entries(rows)

    def test_rejects_duplicate_pinned_path(self):
        rows = self.rows()
        rows.append(dict(rows[0]))
        with self.assertRaises(FaceGaniExtractError):
            select_face_gani_entries(rows)

    def test_export_fails_closed_on_unknown_path_and_wrong_bytes(self):
        with tempfile.TemporaryDirectory() as temp:
            with self.assertRaises(FaceGaniExtractError):
                write_face_gani("common/hand/not_a_face.gani", b"wrong", Path(temp))
            pinned = next(iter(FACE_GANI_PINS))
            with self.assertRaises(FaceGaniExtractError):
                write_face_gani(pinned, b"wrong bytes", Path(temp))

if __name__ == "__main__":
    unittest.main()
