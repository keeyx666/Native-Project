import unittest
from tools.pes_model.pes18_common_face_model_source_extract import (
    TARGETS, CommonFaceExtractError, exact_target_entries,
)


def rows(size=128, decoded=128):
    return [
        {"path": path, "file_size": size, "extract_size": decoded, "id": index}
        for index, path in enumerate(TARGETS)
    ]


class CommonFaceModelSourceExtractTests(unittest.TestCase):
    def test_selects_exact_six_common_face_assets(self):
        selected = exact_target_entries(rows())
        self.assertEqual(tuple(selected), TARGETS)
        self.assertEqual(set(selected), set(TARGETS))

    def test_rejects_missing_exact_target(self):
        with self.assertRaisesRegex(CommonFaceExtractError, "found 0"):
            exact_target_entries(rows()[:-1])

    def test_rejects_duplicate_exact_target(self):
        test_rows = rows()
        test_rows.append(dict(test_rows[0]))
        with self.assertRaisesRegex(CommonFaceExtractError, "found 2"):
            exact_target_entries(test_rows)

    def test_rejects_aggregate_decoded_output_over_two_mib(self):
        with self.assertRaisesRegex(CommonFaceExtractError, "aggregate 2 MiB"):
            exact_target_entries(rows(size=400 * 1024, decoded=400 * 1024))

    def test_rejects_oversized_single_source(self):
        with self.assertRaisesRegex(CommonFaceExtractError, "stored size"):
            exact_target_entries(rows(size=MAX_SIZE, decoded=128))


MAX_SIZE = 512 * 1024 + 1


if __name__ == "__main__":
    unittest.main()
