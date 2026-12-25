import struct
import unittest

from tools.pes_model.pes18_x360_phase400_ask_layout import (
    AskAuditError, compare_asks, parse_ask_bytes,
)


def make_ask(names, parents, rows, xy=None):
    xy = xy or [(0.0, 0.0) for _ in names]
    records = bytearray()
    for parent, coords in zip(parents, xy):
        records.extend(struct.pack(">3fii2f", 0.0, 0.0, 0.0, 0, parent, *coords))
    records_end = 8 + len(records)
    table = b"".join(struct.pack(">4f", *row) for row in rows)
    trailer = struct.pack(">f", 1.0)
    names_start = records_end + len(table) + len(trailer)
    strings = bytearray()
    for i, name in enumerate(names):
        field = 8 + i * 28 + 12
        relative = names_start + len(strings) - field
        struct.pack_into(">i", records, i * 28 + 12, relative)
        strings.extend(name.encode("ascii") + b"\0")
    return struct.pack(">II", 2, len(names)) + bytes(records) + table + trailer + bytes(strings)


class Phase400AskLayoutTests(unittest.TestCase):
    def setUp(self):
        self.names = [f"bone_{i}" for i in range(31)]
        self.parents = [-1] + [0] * 30
        self.rows = [(0.0, 0.0, 0.0, 0.0)] * 2 + [(1.0, 0.0, 0.0, 0.0)] * 30

    def test_relative_names_parent_graph_and_opaque_block(self):
        parsed = parse_ask_bytes(make_ask(self.names, self.parents, self.rows))
        self.assertEqual([x["name"] for x in parsed["bones"]], self.names)
        self.assertEqual(parsed["opaque_block"]["row_count"], 32)
        self.assertEqual(parsed["opaque_block"]["zero_rows"], [0, 1])

    def test_non_unit_rows_are_preserved_without_quaternion_assumption(self):
        rows = self.rows[:]
        rows[2] = (1.0, 0.0, 0.0, -0.9)
        parsed = parse_ask_bytes(make_ask(self.names, self.parents, rows))
        self.assertGreater(parsed["opaque_block"]["rows"][2]["norm_diagnostic_only"], 1.0)

    def test_pair_comparison_tracks_xy_and_block_changes(self):
        anim = parse_ask_bytes(make_ask(self.names, self.parents, self.rows))
        rows = self.rows[:]
        rows[2] = (0.5, 0.5, 0.5, -0.5)
        xy = [(0.0, 0.0) for _ in self.names]
        xy[2] = (0.1, -0.1)
        render = parse_ask_bytes(make_ask(self.names, self.parents, rows, xy))
        result = compare_asks(anim, render)
        self.assertEqual(result["tail_xy_changed_bone_count"], 1)
        self.assertEqual(result["opaque_block"]["differing_row_count"], 1)
        self.assertFalse(result["production_transform_semantics_validated"])

    def test_parent_cycle_rejected(self):
        parents = [1, 0] + [0] * 29
        with self.assertRaises(AskAuditError):
            parse_ask_bytes(make_ask(self.names, parents, self.rows))

    def test_truncated_opaque_block_rejected(self):
        blob = make_ask(self.names, self.parents, self.rows)
        with self.assertRaises(AskAuditError):
            parse_ask_bytes(blob[:8 + 31 * 28 + 100])


if __name__ == "__main__":
    unittest.main()
