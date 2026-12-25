import unittest

from tools.pes_model.pes18_dt10_database_extract import candidate_prefix_offsets


class Dt10PrefixAlignmentTests(unittest.TestCase):
    def test_returns_only_arithmetic_prefix_alignments(self):
        self.assertEqual(candidate_prefix_offsets(677383, 192, 4096)[:3], [7, 199, 391])
        self.assertEqual(candidate_prefix_offsets(28342, 1400, 4096)[:3], [342, 1742, 3142])
        self.assertEqual(candidate_prefix_offsets(97952, 16, 4096)[:3], [0, 16, 32])

    def test_rejects_invalid_bounds(self):
        for args in ((0, 16, 10), (100, 0, 10), (100, 10, -1)):
            with self.subTest(args=args), self.assertRaises(ValueError):
                candidate_prefix_offsets(*args)


if __name__ == "__main__":
    unittest.main()
