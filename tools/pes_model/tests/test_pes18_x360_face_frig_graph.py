#!/usr/bin/env python3
"""Validate the recovered PES2018 X360 Face FRIG unit/parent/channel graph."""
import csv
import json
import re
import unittest
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
ASSETS = ROOT / "app/src/main/assets/asset-packs"


def read_rows(path):
    with path.open(newline="", encoding="utf-8") as handle:
        return list(csv.DictReader(handle))


class FaceFrigGraphTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.units = read_rows(ASSETS / "pes18-x360-face-animation-frig-units.csv")
        cls.channels = read_rows(ASSETS / "pes18-x360-face-animation-channel-map.csv")
        cls.manifest = json.loads(
            (ASSETS / "pes18-x360-face-animation-v1.json").read_text(encoding="utf-8")
        )
        cls.by_unit = {int(row["unit_index"]): row for row in cls.units}

    def test_exact_unit_bone_and_channel_coverage(self):
        self.assertEqual(len(self.units), 32)
        self.assertEqual(sorted(self.by_unit), list(range(32)))
        self.assertEqual(sum(int(r["bone_count"]) for r in self.units), 31)
        channel_ids = [
            int(value)
            for row in self.units
            for value in row["channel_indices"].split(";")
            if value
        ]
        self.assertEqual(len(channel_ids), 59)
        self.assertEqual(sorted(channel_ids), list(range(59)))
        self.assertEqual(len(set(channel_ids)), 59)
        bone_ids = [
            int(value)
            for row in self.units
            for value in row["ask_bone_indices"].split(";")
            if value
        ]
        self.assertEqual(sorted(bone_ids), list(range(31)))
        self.assertEqual(len(set(bone_ids)), 31)

    def test_frig_parent_unit_graph_is_valid_and_acyclic(self):
        parents = {}
        for row in self.units:
            unit = int(row["unit_index"])
            raw_parent = row["parent_unit_index"].strip()
            parent = None if not raw_parent else int(raw_parent)
            self.assertIsNone(parent) if unit == 0 else self.assertIsNotNone(parent)
            if parent is not None:
                self.assertIn(parent, self.by_unit)
                self.assertNotEqual(unit, parent)
            parents[unit] = parent

        for start in parents:
            seen = set()
            current = start
            while current is not None:
                self.assertNotIn(current, seen, f"parentUnit cycle from unit {start}")
                seen.add(current)
                current = parents[current]

        self.assertEqual(parents[0], None)
        self.assertEqual(parents[1], 0)
        self.assertEqual(parents[2], 1)
        self.assertEqual(parents[11], 2)
        self.assertEqual(parents[12], 2)
        self.assertEqual(parents[13], 2)
        self.assertEqual(Counter(r["unit_type_id"] for r in self.units),
                         Counter({"1": 1, "4": 5, "5": 24, "7": 2}))

    def test_high_value_face_units_match_ask_names_and_channels(self):
        expected = {
            0: ("", "0;1", 1),
            1: ("skf_head", "2;3", 7),
            2: ("skf_jaw", "4", 4),
            11: ("skf_lip_b_l", "21;22", 5),
            12: ("skf_lip_b_r", "23;24", 5),
            13: ("skf_lip_b_c", "25;26", 5),
            15: ("skf_eyelid_t_r", "29", 4),
            16: ("skf_eyelid_t_l", "30", 4),
            17: ("skf_eyelid_b_r", "31", 4),
            18: ("skf_eyelid_b_l", "32", 4),
            31: ("NMdriverB", "57;58", 7),
        }
        for unit, (bone, channels, kind) in expected.items():
            row = self.by_unit[unit]
            self.assertEqual(row["ask_bone_names"], bone)
            self.assertEqual(row["channel_indices"], channels)
            self.assertEqual(int(row["unit_type_id"]), kind)

        self.assertEqual([int(row["frig_unit_bytes"]) for row in self.units], [32] * 32)
        for index, row in self.by_unit.items():
            self.assertEqual(int(row["frig_byte_offset"], 0), 0xB0 + index * 0x20)
        self.assertEqual(int(self.by_unit[31]["frig_byte_offset"], 0), 0x490)
        self.assertEqual(0x490 + int(self.by_unit[31]["frig_unit_bytes"]), 0x4B0)

    def test_59_channel_map_rows_agree_with_explicit_frig_units(self):
        self.assertEqual(len(self.channels), 59)
        self.assertEqual(
            sorted(int(row["channel_index"]) for row in self.channels), list(range(59))
        )
        for row in self.channels:
            channel = int(row["channel_index"])
            unit_index = int(row["frig_unit_index"])
            unit = self.by_unit[unit_index]
            self.assertIn(str(channel).split(";")[0], unit["channel_indices"].split(";"))
            self.assertEqual(int(row["unit_type"]), int(unit["unit_type_id"]))
            if unit["ask_bone_names"]:
                self.assertEqual(row["ask_bone_name"], unit["ask_bone_names"])
                self.assertEqual(int(row["ask_bone_index"]),
                                 int(unit["ask_bone_indices"].split(";")[0]))
            else:
                self.assertEqual(row["role"], "root motion")

    def test_pack_manifest_points_to_graph_and_keeps_playback_closed(self):
        rig = self.manifest["face_rig"]
        graph = rig["frig_parent_graph"]
        self.assertEqual(rig["frig_unit_graph_asset"],
                         "asset-packs/pes18-x360-face-animation-frig-units.csv")
        self.assertEqual(graph["units"], 32)
        self.assertEqual(graph["bone_assignments"], 31)
        self.assertEqual(graph["channel_assignments"], 59)
        self.assertEqual(graph["parent_unit_graph"], "acyclic")
        self.assertEqual(graph["unit_record_size_bytes"], 32)
        self.assertEqual(graph["unit_records_start_offset"], 176)
        self.assertEqual(graph["unit_records_end_offset_exclusive"], 1200)
        constraint = graph["face_constraint_block"]
        self.assertEqual((constraint["offset"], constraint["size_bytes"], constraint["end_offset_exclusive"]), (1200, 748, 1948))
        header = constraint["group_header"]
        self.assertEqual(header["header_size_bytes"], 32)
        self.assertEqual(header["child_count"], 5)
        self.assertEqual(header["child_offsets_relative"], [28, 172, 316, 460, 604])
        self.assertEqual(constraint["subblock_names"], ["Eye", "Eyelid", "Mouth", "MirrorL", "MirrorR"])
        groups = {row["name"]: row for row in constraint["children"]}
        self.assertEqual(groups["Eye"]["active_unit_indices"], [3, 4, 5, 6, 9, 10, 14, 15, 16, 17, 18])
        self.assertEqual(groups["Eyelid"]["active_unit_indices"], [9, 10, 15, 16, 17, 18])
        self.assertEqual(groups["Mouth"]["active_unit_indices"], [2, 11, 12, 13, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30])
        self.assertEqual(groups["MirrorL"]["active_unit_count"], 12)
        self.assertEqual(groups["MirrorR"]["active_unit_count"], 12)
        self.assertIn(14, groups["Eye"]["active_unit_indices"])
        self.assertIn("unresolved", constraint["semantics"])
        self.assertEqual(graph["bone_table"], {"offset": 1948, "count": 31, "entry_stride_bytes": 8, "end_offset_exclusive": 2200})
        self.assertFalse(self.manifest["runtime_gate"]["playback_ready"])
        self.assertFalse(
            self.manifest["runtime_gate"]["actual_gani_driven_face_deformation_validated"]
        )
        digest = self.manifest["source_archive"]["sha256"]
        self.assertRegex(digest, re.compile(r"^[0-9a-f]{64}$"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
