import struct
import unittest

from tools.pes_model.pes18_x360_phase400_frig_constraint_audit import (
    EXPECTED_GROUPS, EXPECTED_CHILD_OFFSETS, FrigConstraintError, parse_face_constraint_block,
)


def make_frig():
    data = bytearray(2200)
    block = memoryview(data)[1200:1948]
    struct.pack_into(">7I", block, 0, 32, 5, *EXPECTED_CHILD_OFFSETS)
    for index, relative in enumerate(EXPECTED_CHILD_OFFSETS):
        finish = EXPECTED_CHILD_OFFSETS[index + 1] if index + 1 < len(EXPECTED_CHILD_OFFSETS) else 748
        name = list(EXPECTED_GROUPS)[index]
        expected = EXPECTED_GROUPS[name]
        raw = bytearray(finish - relative)
        struct.pack_into(">I", raw, 0, expected["hash"])
        raw[4:16] = (name.encode("ascii") + b"\0").ljust(12, b"\xfe")
        values = [1.0 if unit in expected["members"] else 0.0 for unit in range(32)]
        struct.pack_into(">32f", raw, 16, *values)
        block[relative:finish] = raw
    return bytes(data)


class FaceFrigConstraintAuditTests(unittest.TestCase):
    def test_five_children_decode_and_order_exactly(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        self.assertEqual(result["size_bytes"], 748)
        self.assertEqual(result["group_header"]["header_size_bytes"], 32)
        self.assertEqual(result["group_header"]["child_count"], 5)
        self.assertEqual(result["group_header"]["child_offsets_relative"], EXPECTED_CHILD_OFFSETS)
        self.assertEqual(result["group_header"]["child_offsets_relative"][0],
                         result["group_header"]["header_size_bytes"] - 4)
        self.assertEqual(result["children"][0]["name_hash_u32_be"], "0x1e7cbe3d")
        self.assertEqual([child["name"] for child in result["children"]],
                         ["Eye", "Eyelid", "Mouth", "MirrorL", "MirrorR"])
        self.assertEqual(
            {row["name"]: row["active_unit_indices"] for row in result["children"]},
            {name: item["members"] for name, item in EXPECTED_GROUPS.items()},
        )

    def test_eye_group_contains_glabella_unit_14(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        eye = next(row for row in result["children"] if row["name"] == "Eye")
        self.assertIn(14, eye["active_unit_indices"])
        self.assertIn("skf_glabella", eye["active_unit_names"])

    def test_all_group_vectors_are_32_wide_binary(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        for group in result["children"]:
            self.assertEqual(group["unit_count"], 32)
            self.assertEqual(len(group["weights_f32_be"]), 32)
            self.assertTrue(all(value in (0.0, 1.0) for value in group["weights_f32_be"]))

    def test_left_and_right_masks_are_disjoint(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        groups = {row["name"]: set(row["active_unit_indices"]) for row in result["children"]}
        self.assertEqual(groups["MirrorL"] & groups["MirrorR"], set())
        self.assertEqual(len(groups["MirrorL"] | groups["MirrorR"]), 24)

    def test_group_membership_is_not_runtime_operation_semantics(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        self.assertIn("runtime constraint", result["interpretation_boundary"])

    def test_wrong_child_offset_is_rejected(self):
        raw = bytearray(make_frig())
        struct.pack_into(">I", raw, 1200 + 8, 0x20)
        with self.assertRaisesRegex(FrigConstraintError, "unexpected Face child offsets"):
            parse_face_constraint_block(bytes(raw), expected_sha256=None)

    def test_non_binary_group_weight_is_rejected(self):
        raw = bytearray(make_frig())
        struct.pack_into(">f", raw, 1200 + 0x1C + 16 + 14 * 4, 0.5)
        with self.assertRaisesRegex(FrigConstraintError, "non-binary weights"):
            parse_face_constraint_block(bytes(raw), expected_sha256=None)

    def test_group_unit_mismatch_is_rejected(self):
        raw = bytearray(make_frig())
        struct.pack_into(">f", raw, 1200 + 0x1C + 16 + 14 * 4, 0.0)
        with self.assertRaisesRegex(FrigConstraintError, "unit membership mismatch"):
            parse_face_constraint_block(bytes(raw), expected_sha256=None)

    def test_truncated_group_block_is_rejected(self):
        with self.assertRaisesRegex(FrigConstraintError, "outside FRIG bounds"):
            parse_face_constraint_block(make_frig()[:1947], expected_sha256=None)


if __name__ == "__main__":
    unittest.main(verbosity=2)
