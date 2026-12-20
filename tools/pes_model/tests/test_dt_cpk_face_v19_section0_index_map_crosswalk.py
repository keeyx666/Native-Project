import struct
import tempfile
import unittest
import zlib
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_section0_index_map_crosswalk import inspect


def make_model():
    payload = bytearray(0x4000)
    payload[:5] = b"MODEL"
    payload[8:12] = (0x10).to_bytes(4, "big")
    payload[12:16] = (19).to_bytes(4, "big")
    root = 0x18
    struct.pack_into(">3I", payload, root, 12, 11, 4)
    sections = [0x50, 0x100, 0x120, 0x140, 0x160, 0x200, 0x300, 0x320, 0x340, 0x360, 0x380]
    for i, base in enumerate(sections):
        struct.pack_into(">I", payload, root + 12 + i * 4, base - root)
    # Section 0: five pointers; pointer 0 is unused by this crosswalk.
    struct.pack_into(">3I", payload, 0x50, 12, 5, 4)
    descriptors = [0x500, 0x540, 0x580, 0x5C0]
    lists = [[0, 1, 2], [2, 3], [3, 4], [4, 5]]
    for slot, (desc, values) in enumerate(zip(descriptors, lists), start=1):
        struct.pack_into(">I", payload, 0x50 + 12 + slot * 4, desc - 0x50)
        struct.pack_into(">3I", payload, desc, 16, 1, 12)
        data_rel = 0x20
        struct.pack_into(">3I", payload, desc + 16, data_rel, 1, len(values))
        struct.pack_into(">" + "H" * len(values), payload, desc + data_rel, *values)
    # Section 5: 40 relative name pointers and unique NUL-terminated names.
    struct.pack_into(">3I", payload, 0x200, 12, 40, 4)
    cursor = 0x200 + 12 + 40 * 4
    for i in range(40):
        name = f"bone_{i}".encode("ascii") + b"\\0"
        struct.pack_into(">I", payload, 0x200 + 12 + i * 4, cursor - 0x200)
        payload[cursor:cursor + len(name)] = name
        cursor += len(name)
    return bytes(payload)


def wrap(payload):
    compressed = zlib.compress(payload)
    return b"\\x00\\x00\\x00WESYS" + len(compressed).to_bytes(4, "big") + len(payload).to_bytes(4, "big") + compressed


class Section0IndexMapTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.path = Path(self.tmp.name) / "3214" / "face_high_x360.model"
        self.path.parent.mkdir()
        self.payload = make_model()
        self.path.write_bytes(wrap(self.payload))

    def tearDown(self):
        self.tmp.cleanup()

    def test_resolves_all_four_type1_lists(self):
        report = inspect(self.path)
        self.assertEqual([x["entry_count"] for x in report["section0_type1_index_maps"]], [3, 2, 2, 2])
        self.assertEqual(report["section0_type1_index_maps"][0]["resolved_names"][1], "bone_1")

    def test_rejects_out_of_range_name_index(self):
        bad = bytearray(self.payload)
        struct.pack_into(">H", bad, 0x520, 40)
        self.path.write_bytes(wrap(bytes(bad)))
        with self.assertRaisesRegex(ValueError, "outside section-5"):
            inspect(self.path)

    def test_rejects_non_type1_descriptor(self):
        bad = bytearray(self.payload)
        struct.pack_into(">I", bad, 0x554, 2)
        self.path.write_bytes(wrap(bytes(bad)))
        with self.assertRaisesRegex(ValueError, "type-1"):
            inspect(self.path)

    def test_rejects_incomplete_wesys_wrapper(self):
        self.path.write_bytes(self.path.read_bytes()[:-1])
        with self.assertRaises(ValueError):
            inspect(self.path)


if __name__ == "__main__":
    unittest.main()
