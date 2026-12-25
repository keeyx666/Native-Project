import struct
import unittest

from tools.pes_model.pes18_x360_phase400_frig_constraint_audit import (
    EXPECTED_MASKS, EXPECTED_MASK_HASHES, FrigConstraintError, parse_face_constraint_block,
)


def make_frig():
    data = bytearray(2200)
    block = memoryview(data)[1200:1948]
    struct.pack_into(">8I", block, 0, 32, 5, 28, 172, 316, 460, 604, 0x1E7CBE3D)
    table_start = 32
    eye = b"Eye\0" + b"\xfe" * 8 + struct.pack(">4f", 0.0, 0.0, 0.0, 1.0)
    block[table_start:table_start + 28] = eye
    for index in range(1, 5):
        struct.pack_into(">7f", block, table_start + index * 28, *([0.0] * 7))
    for relative, (name, members) in zip([172, 316, 460, 604], EXPECTED_MASKS.items()):
        struct.pack_into(">I", block, relative, EXPECTED_MASK_HASHES[name])
        block[relative + 4:relative + 16] = (name.encode("ascii") + b"\0").ljust(12, b"\xfe")
        values = [1.0 if unit in members else 0.0 for unit in range(32)]
        struct.pack_into(">32f", block, relative + 16, *values)
    return bytes(data)


class FaceFrigConstraintAuditTests(unittest.TestCase):
    def test_four_binary_masks_decode_exactly(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        self.assertEqual(result["size_bytes"], 748)
        self.assertEqual(result["header"]["table_record_count"], 5)
        self.assertEqual(result["table_records"][0]["label"], "Eye")
        self.assertEqual({m["name"]: m["active_unit_indices"] for m in result["masks"]}, EXPECTED_MASKS)

    def test_masks_are_32_wide_and_binary(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        for mask in result["masks"]:
            self.assertEqual(mask["unit_count"], 32)
            self.assertEqual(len(mask["weights_f32_be"]), 32)
            self.assertTrue(all(value in (0.0, 1.0) for value in mask["weights_f32_be"]))

    def test_mask_names_join_to_expected_frig_units(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        eyelid = next(mask for mask in result["masks"] if mask["name"] == "Eyelid")
        self.assertEqual(eyelid["active_unit_names"], [
            "skf_orbicularisoculi_b_r", "skf_orbicularisoculi_b_l",
            "skf_eyelid_t_r", "skf_eyelid_t_l", "skf_eyelid_b_r", "skf_eyelid_b_l",
        ])

    def test_unknown_semantic_effect_is_not_promoted(self):
        result = parse_face_constraint_block(make_frig(), expected_sha256=None)
        self.assertIn("not assigned", result["interpretation_boundary"])

    def test_wrong_record_stride_rejected(self):
        raw = bytearray(make_frig())
        struct.pack_into(">I", raw, 1208, 24)
        with self.assertRaisesRegex(FrigConstraintError, "unexpected Face block header"):
            parse_face_constraint_block(bytes(raw), expected_sha256=None)

    def test_non_binary_mask_weight_rejected(self):
        raw = bytearray(make_frig())
        struct.pack_into(">f", raw, 1200 + 172 + 16 + 9 * 4, 0.5)
        with self.assertRaisesRegex(FrigConstraintError, "non-binary weight"):
            parse_face_constraint_block(bytes(raw), expected_sha256=None)

    def test_mask_unit_mismatch_rejected(self):
        raw = bytearray(make_frig())
        struct.pack_into(">f", raw, 1200 + 172 + 16, 1.0)
        with self.assertRaisesRegex(FrigConstraintError, "unit membership mismatch"):
            parse_face_constraint_block(bytes(raw), expected_sha256=None)

    def test_truncated_block_rejected(self):
        with self.assertRaisesRegex(FrigConstraintError, "outside FRIG bounds"):
            parse_face_constraint_block(make_frig()[:1947], expected_sha256=None)


if __name__ == "__main__":
    unittest.main(verbosity=2)
