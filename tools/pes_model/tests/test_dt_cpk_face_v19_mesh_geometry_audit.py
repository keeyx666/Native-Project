import sys
import unittest
import zlib
import struct
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys, inspect_payload


def make_payload():
    b = bytearray(0x2E1B0)
    b[:8] = b"MODEL\0\0\0"
    b[8:12] = (0x10).to_bytes(4, "big")
    b[12:16] = (19).to_bytes(4, "big")
    root = 0x18
    struct.pack_into(">3I", b, root, 12, 11, 4)
    ptrs = [0x20, 0xADC, 0x2DB28, 0x2DBC8, 0x2DC7C, 0x2DE08, 0x2E0D8, 0x2E154, 0x2E12C, 0x2E138, 0x2E144]
    struct.pack_into(">11I", b, root + 12, *ptrs)
    geom_base = root + ptrs[1]
    mesh_base = root + ptrs[4]
    mat_base = root + ptrs[6]
    struct.pack_into(">3I", b, geom_base, 12, 4, 20)
    struct.pack_into(">3I", b, mesh_base, 12, 4, 24)
    struct.pack_into(">3I", b, mat_base, 12, 4, 4)
    names = ["face_phong", "eyelash_mat", "eyeocclusion_lambert", "head_phong"]
    for i, name in enumerate(names):
        rel = 0x40 + i * 0x20
        struct.pack_into(">I", b, mat_base + 12 + i * 4, rel)
        start = mat_base + rel
        b[start:start + len(name) + 1] = name.encode() + b"\0"
    for i in range(4):
        geom_addr = geom_base + 12 + i * 20
        vs_off = 0x1A0 + i * 0x10
        fd_off = 0x250 + i * 0x24
        struct.pack_into(">5I", b, geom_addr, 1, vs_off, fd_off, 0, 0)
        vs_addr = geom_base + vs_off
        fields_off = 0x300 + i * 0x40
        struct.pack_into(">3I", b, vs_addr, 12, 1, 4)
        struct.pack_into(">I", b, vs_addr + 12, fields_off)
        fields_addr = geom_base + fields_off
        struct.pack_into(">3I", b, fields_addr, 20, 1, 20)
        struct.pack_into(">2I", b, fields_addr + 12, 0, 0)
        pos_off = 0x1000 + i * 42
        struct.pack_into(">5I", b, fields_addr + 20, pos_off, 2, 5, 3, 0)
        struct.pack_into(">9f", b, geom_base + pos_off, 0, 0, 0, 1, 0, 0, 0, 1, 0)
        idx_off = pos_off + 36
        face_array = geom_base + fd_off
        struct.pack_into(">3I", b, face_array, 12, 1, 24)
        struct.pack_into(">6I", b, face_array + 12, idx_off, 1, 1, 3, 0, 0)
        struct.pack_into(">3H", b, geom_base + idx_off, 0, 1, 2)
        mesh_addr = mesh_base + 12 + i * 24
        material_addr = mat_base + 12 + i * 4
        struct.pack_into(">6I", b, mesh_addr,
                         (geom_addr - mesh_base) & 0xFFFFFFFF, 0, 0,
                         (material_addr - mesh_base) & 0xFFFFFFFF, 0, 0)
    return bytes(b)


def wrap(payload, declared_size=None):
    packed = zlib.compress(payload)
    expected = len(payload) if declared_size is None else declared_size
    return b"\x01\x10\x01WESYS" + len(packed).to_bytes(4, "big") + expected.to_bytes(4, "big") + packed



class FaceV19MeshGeometryAuditTests(unittest.TestCase):
    def test_strict_wesys_decode(self):
        payload = make_payload()
        self.assertEqual(decode_wesys(wrap(payload)), payload)

    def test_reject_wesys_output_larger_than_declared_size(self):
        payload = make_payload()
        with self.assertRaisesRegex(ValueError, "exceeds declared decoded size"):
            decode_wesys(wrap(payload, declared_size=32))

    def test_reject_wesys_output_larger_than_declared_size(self):
        payload = make_payload()
        with self.assertRaisesRegex(ValueError, "exceeds declared decoded size"):
            decode_wesys(wrap(payload, declared_size=32))

    def test_mesh_geometry_index_and_material_crosswalk(self):
        report = inspect_payload(make_payload(), "fixture")
        self.assertEqual(report["summary"]["vertex_total"], 12)
        self.assertEqual(report["summary"]["triangle_total"], 4)
        self.assertEqual([m["material"]["name"] for m in report["meshes"]],
                         ["face_phong", "eyelash_mat", "eyeocclusion_lambert", "head_phong"])
        self.assertTrue(all(m["index"]["all_indices_within_vertex_range"] for m in report["meshes"]))
        self.assertTrue(all(m["packed_buffer_range"]["all_attribute_and_index_ranges_contiguous"] for m in report["meshes"]))

    def test_reject_index_outside_mesh_vertex_range(self):
        b = bytearray(make_payload())
        struct.pack_into(">H", b, 0xAF4 + 0x1000 + 36, 3)
        with self.assertRaisesRegex(ValueError, "exceeds vertex count"):
            inspect_payload(bytes(b))

    def test_reject_wrong_material_pointer(self):
        b = bytearray(make_payload())
        struct.pack_into(">I", b, 0x2DC94 + 12 + 12, 0x1234)
        with self.assertRaisesRegex(ValueError, "material pointer"):
            inspect_payload(bytes(b))

    def test_reject_gapped_mesh_segment(self):
        b = bytearray(make_payload())
        struct.pack_into(">I", b, 0xAF4 + 0x250 + 12, 0x1000 + 36 + 2)
        with self.assertRaisesRegex(ValueError, "gap or overlap"):
            inspect_payload(bytes(b))


if __name__ == "__main__":
    unittest.main()
