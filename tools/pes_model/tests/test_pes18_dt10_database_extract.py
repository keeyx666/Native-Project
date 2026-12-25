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


    def test_validates_zero_prefix_x360_big_endian_identity_links(self):
        import struct
        from tools.pes_model.pes18_dt10_database_extract import (
            validate_x360_big_endian_tables,
        )
        player = bytearray(192)
        struct.pack_into(">I", player, 8, 0x02E9)
        player[144:154] = b"player-one"
        team = bytearray(1400)
        struct.pack_into(">I", team, 8, 1)
        team[24:28] = b"club"
        assignment = struct.pack(">IIII", 1, 0x02E9, 1, 0x17000000)
        result = validate_x360_big_endian_tables(bytes(player), bytes(team), assignment)
        self.assertTrue(result["cross_reference_valid"])
        self.assertEqual(result["player"]["first_ids"], [0x02E9])
        self.assertEqual(result["team"]["first_ids"], [1])
        self.assertEqual(result["player_assignment"]["record_count"], 1)


if __name__ == "__main__":
    unittest.main()
