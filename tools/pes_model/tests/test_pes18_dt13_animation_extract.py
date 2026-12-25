import unittest
from tools.pes_model.pes18_dt13_animation_extract import (
    Dt13AnimationAuditError, EXPECTED_EXTENSION_COUNTS, safe_relative_path,
    select_animation_entries,
)

class Dt13AnimationSelectionTests(unittest.TestCase):
    def test_rejects_absolute_and_traversal_paths(self):
        self.assertIsNone(safe_relative_path("../common/face.gani"))
        self.assertIsNone(safe_relative_path("/common/face.gani"))
        self.assertEqual(safe_relative_path("common\\face.gani"), "common/face.gani")

    def test_selects_exact_extensions(self):
        rows = []
        for suffix, count in EXPECTED_EXTENSION_COUNTS.items():
            for index in range(count):
                rows.append({"path": f"common/anime/test/{index}{suffix}"})
        self.assertEqual(len(select_animation_entries(rows)), sum(EXPECTED_EXTENSION_COUNTS.values()))

    def test_rejects_duplicate_casefolded_paths(self):
        rows = [{"path": "common/anime/face.gani"}, {"path": "COMMON/ANIME/FACE.GANI"}]
        with self.assertRaises(Dt13AnimationAuditError):
            select_animation_entries(rows)

    def test_rejects_unexpected_extension_counts(self):
        with self.assertRaises(Dt13AnimationAuditError):
            select_animation_entries([{"path": "common/anime/only.gani"}])

if __name__ == "__main__":
    unittest.main()
