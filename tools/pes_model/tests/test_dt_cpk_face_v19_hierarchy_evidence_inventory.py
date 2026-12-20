import sys
import struct
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_hierarchy_evidence_inventory import parse_name_table, parse_transform_array


class FaceV19HierarchyEvidenceTests(unittest.TestCase):
    def test_parse_exact_name_table(self):
        data = bytearray(1024)
        base = 16
        struct.pack_into(">3I", data, base, 12, 40, 4)
        cursor = base + 12 + 40 * 4
        for i in range(40):
            struct.pack_into(">I", data, base + 12 + i * 4, cursor - base)
            value = f"bone_{i:02d}".encode("ascii") + bytes([0])
            data[cursor:cursor + len(value)] = value
            cursor += len(value)
        self.assertEqual(len(parse_name_table(bytes(data), base)), 40)

    def test_reject_duplicate_names(self):
        data = bytearray(512)
        base = 8
        struct.pack_into(">3I", data, base, 12, 40, 4)
        for i in range(40):
            struct.pack_into(">I", data, base + 12 + i * 4, 240 - base)
        data[240:245] = b"same" + bytes([0])
        with self.assertRaisesRegex(ValueError, "not unique"):
            parse_name_table(bytes(data), base)

    def test_parse_transform_array_with_40_records(self):
        data = bytearray(4096)
        section0 = 16
        struct.pack_into(">3I", data, section0, 12, 5, 4)
        matrix_array = section0 + 32
        struct.pack_into(">I", data, section0 + 12, 32)
        struct.pack_into(">3I", data, matrix_array, 16, 40, 12)
        records = matrix_array + 16
        cursor = matrix_array + 16 + 40 * 12
        for i in range(40):
            struct.pack_into(">3I", data, records + i * 12, cursor - matrix_array, 7, 1)
            struct.pack_into(">12f", data, cursor, *([1.0, 0.0, 0.0, 0.0,
                                                     0.0, 1.0, 0.0, 0.0,
                                                     0.0, 0.0, 1.0, 0.0]))
            cursor += 48
        self.assertEqual(len(parse_transform_array(bytes(data), section0)), 40)

    def test_reject_wrong_transform_record_type(self):
        data = bytearray(4096)
        section0 = 16
        struct.pack_into(">3I", data, section0, 12, 5, 4)
        matrix_array = section0 + 32
        struct.pack_into(">I", data, section0 + 12, 32)
        struct.pack_into(">3I", data, matrix_array, 16, 40, 12)
        records = matrix_array + 16
        cursor = matrix_array + 16 + 40 * 12
        for i in range(40):
            struct.pack_into(">3I", data, records + i * 12, cursor - matrix_array, 6 if i == 0 else 7, 1)
            struct.pack_into(">12f", data, cursor, *([1.0, 0.0, 0.0, 0.0,
                                                     0.0, 1.0, 0.0, 0.0,
                                                     0.0, 0.0, 1.0, 0.0]))
            cursor += 48
        with self.assertRaisesRegex(ValueError, "type-7"):
            parse_transform_array(bytes(data), section0)


if __name__ == "__main__":
    unittest.main()
