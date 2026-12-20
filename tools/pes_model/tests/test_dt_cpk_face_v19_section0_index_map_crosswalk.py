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
    # Section 0: five pointers; slots 1-4 are type-1 u16 name-index lists.
    struct.pack_into(">3I", payload, 0x50, 12, 5, 4)
    descriptors = [0x500, 0x540, 0x580, 0x5C0]
    pointer_arrays = [0x1000, 0x1010, 0x1020, 0x1030]
    lists = [[0, 1, 2], [2, 3], [3, 4], [4, 5]]
    for slot, (desc, pointer_array, values) in enumerate(zip(descriptors, pointer_arrays, lists), start=1):
        struct.pack_into(">I", payload, 0x50 + 12 + slot * 4, desc - 0x50)
        struct.pack_into(">3I", payload, desc, 16, 1, 12)
        data_rel = 0x300
        struct.pack_into(">3I", payload, desc + 16, data_rel, 1, len(values))
        struct.pack_into(">" + "H" * len(values), payload, desc + data_rel, *values)
        struct.pack_into(">3I", payload, pointer_array, 12, 1, 4)
        struct.pack_into(">i", payload, pointer_array + 12, desc - 0x160)
    # Section 4: four mesh records point through one-entry pointer arrays
    # to the four section-0 descriptors.
    struct.pack_into(">3I", payload, 0x160, 12, 4, 24)
    for i, pointer_array in enumerate(pointer_arrays):
        struct.pack_into(">6I", payload, 0x16C + i * 24, 0, pointer_array - 0x160, 0, 0, 0, 0)
    # Section 5: 40 relative name pointers and unique NUL-terminated names.
    struct.pack_into(">3I", payload, 0x200, 12, 40, 4)
    cursor = 0x200 + 12 + 40 * 4
    for i in range(40):
        name = f"bone_{i}".encode("ascii") + b"\\0"
        struct.pack_into(">I", payload, 0x200 + 12 + i * 4, cursor - 0x200)
        payload[cursor:cursor + len(name)] = name
        cursor += len(name)
    # The production invariant for mesh 0 is 31 skf names + head + neck.
    # Replace names 0..30 with skf_ names, preserving 40 unique entries.
    cursor = 0x200 + 12 + 40 * 4
    for i in range(40):
        name = (f"skf_bone_{i}" if i < 31 else ("sk_head" if i == 31 else "sk_neck" if i == 32 else f"other_{i}")).encode("ascii") + b"\\0"
        struct.pack_into(">I", payload, 0x200 + 12 + i * 4, cursor - 0x200)
        payload[cursor:cursor + len(name)] = name
        cursor += len(name)
    # Use all 31 skf indices plus head/neck in mesh 0.
    struct.pack_into(">3I", payload, 0x500 + 16, 0x300, 1, 33)
    struct.pack_into(">" + "H" * 33, payload, 0x800, *list(range(31)) + [31, 32])
    return bytes(payload)

def wrap(payload):
    compressed = zlib.compress(payload)
    return b"\x00\x00\x00WESYS" + len(compressed).to_bytes(4, "big") + len(payload).to_bytes(4, "big") + compressed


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
        self.assertEqual([x["entry_count"] for x in report["section0_type1_index_maps"]], [33, 2, 2, 2])
        self.assertEqual(report["section0_type1_index_maps"][0]["resolved_names"][1], "skf_bone_1")
        self.assertTrue(report["mesh0_palette_set_matches_31_face_skf_plus_head_neck"])
        self.assertEqual([x["entry_count"] for x in report["section4_mesh_palette_crosswalk"]], [33, 2, 2, 2])

    def test_rejects_out_of_range_name_index(self):
        bad = bytearray(self.payload)
        struct.pack_into(">H", bad, 0x800, 40)
        self.path.write_bytes(wrap(bytes(bad)))
        with self.assertRaisesRegex(ValueError, "outside section-5"):
            inspect(self.path)

    def test_rejects_non_type1_descriptor(self):
        bad = bytearray(self.payload)
        struct.pack_into(">I", bad, 0x514, 2)
        self.path.write_bytes(wrap(bytes(bad)))
        with self.assertRaisesRegex(ValueError, "type-1"):
            inspect(self.path)

    def test_rejects_incomplete_wesys_wrapper(self):
        self.path.write_bytes(self.path.read_bytes()[:-1])
        with self.assertRaises(ValueError):
            inspect(self.path)


if __name__ == "__main__":
    unittest.main()
