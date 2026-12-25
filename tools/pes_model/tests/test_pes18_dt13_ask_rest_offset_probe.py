import csv
import struct
from collections import Counter
import unittest
from pathlib import Path

from tools.pes_model.pes18_dt13_ask_rest_offset_probe import (
    BONE_NAMES,
    DATA_END_OFFSET,
    EXPECTED_DATA_END,
    EXPECTED_NAME_START,
    PARENT_INDEX,
    RECORD_START,
    RECORD_STRIDE,
    AskProbeError,
    parse_ask_payload,
)


CHILD_POINTERS = (
    0x549, 0x535, 0x526, 0x517, 0x508, 0x4F9, 0x4F4, 0x4EF, 0x4EC, 0x4E9,
    0x4D9, 0x4C9, 0x4B9, 0x4AA, 0x49D, 0x490, 0x483, 0x476, 0x463, 0x456,
    0x449, 0x439, 0x429, 0x41B, 0x40D, 0x3FD, 0x3ED, 0x3DD, 0x3CD, 0x3BD,
)


def make_ask_fixture():
    data = bytearray(1827)
    struct.pack_into(">II", data, 0, 2, 31)
    struct.pack_into(">I", data, DATA_END_OFFSET, EXPECTED_DATA_END)
    struct.pack_into(">I", data, 0x18, 0xFFFFFFFF)

    for row_index, name in enumerate(BONE_NAMES[1:]):
        offset = RECORD_START + row_index * RECORD_STRIDE
        xyz = (row_index * 0.001, -row_index * 0.002, row_index * 0.003)
        struct.pack_into(
            ">II3fII",
            data,
            offset,
            CHILD_POINTERS[row_index],
            PARENT_INDEX[name],
            *xyz,
            0xA0000000 + row_index,
            0xB0000000 + row_index,
        )

    root_offset = RECORD_START + 30 * RECORD_STRIDE
    struct.pack_into(">II3fII", data, root_offset, 0, 0, 0.0, 0.0, 0.0, 0x3F800000, 0)

    names = b"".join(name.encode("ascii") + b"\0" for name in BONE_NAMES)
    data[EXPECTED_NAME_START:EXPECTED_NAME_START + len(names)] = names
    return data


class Dt13AskRestOffsetProbeTests(unittest.TestCase):
    def test_parses_all_xyz_rest_offsets_and_phase399_parent_order(self):
        result = parse_ask_payload(bytes(make_ask_fixture()), "animation")

        self.assertEqual(result["version"], 2)
        self.assertEqual(result["bone_count"], 31)
        self.assertEqual(result["record_table"]["end"], 0x394)
        self.assertEqual(len(result["bones"]), 31)
        self.assertEqual(result["record_order"], "child bone indices 1..30 followed by the root record for bone index 0")
        self.assertEqual(result["format_variant"], "PES2018_X360_big_endian_v2")
        self.assertEqual(result["header_byte_order"], "big_endian")
        self.assertEqual(result["record_table"], {
            "offset": 0x30, "stride": 28, "count": 31, "end": 0x394
        })
        self.assertEqual(result["pointer_data_end_offset"], 0x55C)
        self.assertEqual(result["bone_names_offset"], 0x570)
        self.assertEqual(result["pointer_target_count"], 30)

        jaw = result["bones"][0]
        self.assertEqual(jaw["bone_index"], 1)
        self.assertEqual(jaw["bone_name"], "skf_jaw")
        self.assertEqual(jaw["parent_index"], 0)
        self.assertEqual(jaw["parent_name"], "skf_head")
        self.assertEqual(jaw["rest_offset_xyz"], [0.0, 0.0, 0.0])
        self.assertGreater(jaw["pointer_span_size_bytes"], 0)
        self.assertEqual(len(jaw["pointer_span_sha256"]), 64)

        lower_lip = next(row for row in result["bones"] if row["bone_name"] == "skf_lip_b_l")
        self.assertEqual(lower_lip["parent_index"], 1)
        for actual, expected in zip(lower_lip["rest_offset_xyz"], [0.009, -0.018, 0.027]):
            self.assertAlmostEqual(actual, expected, places=7)

        root = result["bones"][30]
        self.assertEqual(root["bone_index"], 0)
        self.assertEqual(root["bone_name"], "skf_head")
        self.assertEqual(root["parent_index"], -1)
        self.assertIsNone(root["pointer_span_sha256"])
        self.assertEqual(root["record_parent_field"], 0)
        self.assertEqual(root["record_tail_u32_be"], [0x3F800000, 0])
        self.assertEqual(jaw["pointer_span_range"][1], 0x55C)
        self.assertEqual(lower_lip["pointer_target_offset"], 0x4E9)


    def test_phase401_committed_snapshot_has_all_31_xyz_rows_and_only_three_differences(self):
        root = Path(__file__).resolve().parents[3]
        snapshot = root / "docs" / "phases" / "data" / "PHASE401_DT13_FACE_ASK_REST_OFFSET_AUDIT.csv"
        with snapshot.open("r", encoding="utf-8", newline="") as stream:
            rows = list(csv.DictReader(stream))

        self.assertEqual(len(rows), 31)
        self.assertEqual([row["bone_name"] for row in rows], list(BONE_NAMES))

        changed = [row for row in rows if float(row["delta_length_source_units"]) > 1e-9]
        self.assertEqual(
            {row["bone_name"] for row in changed},
            {"skf_lip_b_l", "skf_lip_b_r", "skf_lip_b_c"},
        )
        self.assertEqual(
            sum(float(row["delta_length_source_units"]) == 0.0 for row in rows),
            28,
        )
        self.assertTrue(all(row["delta_z"] == "0" for row in changed))
        self.assertTrue(all(row["anim_z"] == row["render_z"] for row in changed))
        self.assertTrue(all(row["parent_index"] == "1" for row in changed))

        pointer_rows = [row for row in rows if row["bone_name"] != "skf_head"]
        self.assertEqual(len(pointer_rows), 30)
        self.assertEqual(
            Counter(int(row["anim_pointer_span_size_bytes"]) for row in pointer_rows),
            Counter({16: 10, 13: 6, 15: 5, 19: 2, 5: 2, 3: 2, 14: 2, 20: 1}),
        )
        self.assertEqual(
            Counter(int(row["render_pointer_span_size_bytes"]) for row in pointer_rows),
            Counter({16: 10, 13: 6, 15: 5, 19: 2, 5: 2, 3: 2, 14: 2, 20: 1}),
        )
        identical_spans = [
            row for row in pointer_rows
            if row["anim_pointer_span_size_bytes"] == row["render_pointer_span_size_bytes"]
            and row["anim_pointer_span_sha256"] == row["render_pointer_span_sha256"]
        ]
        self.assertEqual([row["bone_name"] for row in identical_spans], ["skf_lip_b_l"])
        self.assertEqual(len(pointer_rows) - len(identical_spans), 29)
        for row in pointer_rows:
            self.assertGreater(int(row["anim_pointer_span_size_bytes"]), 0)
            self.assertGreater(int(row["render_pointer_span_size_bytes"]), 0)
            self.assertEqual(len(row["anim_pointer_span_sha256"]), 64)
            self.assertEqual(len(row["render_pointer_span_sha256"]), 64)
            self.assertTrue(row["anim_pointer_target_offset"].startswith("0x"))
            self.assertTrue(row["render_pointer_target_offset"].startswith("0x"))

        eyelid_t_l = next(row for row in rows if row["bone_name"] == "skf_eyelid_t_l")
        self.assertEqual(eyelid_t_l["anim_record_parent_field"], "0")
        self.assertEqual(eyelid_t_l["render_record_parent_field"], "0")
        self.assertEqual(eyelid_t_l["anim_record_tail_u32_be"], "0x00000000;0x00760038")
        eyelid_t_r = next(row for row in rows if row["bone_name"] == "skf_eyelid_t_r")
        self.assertEqual(eyelid_t_r["render_record_tail_u32_be"], "0x00000000;0x0003c2f2")
        self.assertEqual(
            sum(row["anim_record_tail_u32_be"] != "0x00000000;0x00000000" for row in rows[1:]),
            1,
        )
        self.assertEqual(
            sum(row["render_record_tail_u32_be"] != "0x00000000;0x00000000" for row in rows[1:]),
            1,
        )

        expected_lengths = {
            "skf_lip_b_l": 0.161983313,
            "skf_lip_b_r": 0.161983321,
            "skf_lip_b_c": 0.178907327,
        }
        for row in changed:
            self.assertAlmostEqual(
                float(row["delta_length_source_units"]),
                expected_lengths[row["bone_name"]],
                places=9,
            )

        root_row = rows[0]
        self.assertEqual(root_row["bone_index"], "0")
        self.assertEqual(root_row["parent_index"], "-1")
        self.assertEqual(root_row["anim_record_parent_field"], "0")
        self.assertEqual(root_row["render_record_parent_field"], "0")
        self.assertEqual(root_row["anim_record_tail_u32_be"], "0x3f800000;0x00000000")
        self.assertEqual(root_row["render_record_tail_u32_be"], "0x3f800000;0x00000000")
        self.assertEqual(root_row["anim_pointer_target_offset"], "")
        self.assertEqual(root_row["render_pointer_target_offset"], "")
        self.assertEqual(root_row["anim_pointer_span_sha256"], "")
        self.assertEqual(root_row["render_pointer_span_sha256"], "")

    def test_rejects_little_endian_44_byte_pc_style_header(self):
        data = make_ask_fixture()
        struct.pack_into("<I", data, 0, 2)
        with self.assertRaises(AskProbeError):
            parse_ask_payload(bytes(data), "animation")

    def test_rejects_unsupported_ask_variant(self):
        with self.assertRaisesRegex(AskProbeError, "unsupported Face ASK variant"):
            parse_ask_payload(bytes(make_ask_fixture()), "other")

    def test_rejects_nonzero_reserved_header_fields(self):
        for offset in (8, 0x1C, 0x20, 0x24, 0x28, 0x2C):
            with self.subTest(offset=offset):
                data = make_ask_fixture()
                struct.pack_into(">I", data, offset, 1)
                with self.assertRaisesRegex(AskProbeError, "reserved header fields"):
                    parse_ask_payload(bytes(data), "animation")
    def test_rejects_changed_name_table_boundary(self):
        data = make_ask_fixture()
        struct.pack_into(">I", data, DATA_END_OFFSET, EXPECTED_DATA_END - 4)
        with self.assertRaises(AskProbeError):
            parse_ask_payload(bytes(data), "animation")

    def test_rejects_parent_index_that_disagrees_with_phase399_ask_map(self):
        data = make_ask_fixture()
        jaw_record = RECORD_START
        struct.pack_into(">I", data, jaw_record + 4, 2)
        with self.assertRaises(AskProbeError):
            parse_ask_payload(bytes(data), "animation")

    def test_rejects_non_descending_record_pointers(self):
        data = make_ask_fixture()
        second_record = RECORD_START + RECORD_STRIDE
        struct.pack_into(">I", data, second_record, 0x54F)
        with self.assertRaises(AskProbeError):
            parse_ask_payload(bytes(data), "animation")

    def test_rejects_non_finite_xyz_components(self):
        data = make_ask_fixture()
        jaw_record = RECORD_START
        struct.pack_into(">f", data, jaw_record + 8, float("nan"))
        with self.assertRaises(AskProbeError):
            parse_ask_payload(bytes(data), "animation")

    def test_rejects_wrong_name_table(self):
        data = make_ask_fixture()
        data[EXPECTED_NAME_START:EXPECTED_NAME_START + len(b"skf_head")] = b"skf_xxx"
        with self.assertRaises(AskProbeError):
            parse_ask_payload(bytes(data), "animation")

    def test_rejects_wrong_size_or_root_parent_sentinel(self):
        with self.assertRaises(AskProbeError):
            parse_ask_payload(bytes(100), "animation")
        data = make_ask_fixture()
        struct.pack_into(">I", data, 0x18, 0)
        with self.assertRaises(AskProbeError):
            parse_ask_payload(bytes(data), "animation")


if __name__ == "__main__":
    unittest.main()
