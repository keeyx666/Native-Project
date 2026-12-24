import json
import struct
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_playersuit_skin_glb_export import (
    gltf_column_major,
    mat4_inverse_affine,
    mat4_multiply,
    matrix4_from_3x4,
    transform_point,
    validate_glb_container,
    write_glb,
)


class AffineMatrixExportTests(unittest.TestCase):
    def test_row_major_affine_inverse_composes_to_identity(self):
        matrix = matrix4_from_3x4([
            0.0, -1.0, 0.0, 1.0,
            1.0, 0.0, 0.0, 2.0,
            0.0, 0.0, 1.0, 3.0,
        ])
        inverse = mat4_inverse_affine(matrix)
        result = mat4_multiply(matrix, inverse)
        for row in range(4):
            for column in range(4):
                self.assertAlmostEqual(
                    result[row][column],
                    1.0 if row == column else 0.0,
                    places=8,
                )

    def test_column_major_gltf_matrix_serialization(self):
        matrix = [
            [1.0, 2.0, 3.0, 4.0],
            [5.0, 6.0, 7.0, 8.0],
            [9.0, 10.0, 11.0, 12.0],
            [13.0, 14.0, 15.0, 16.0],
        ]
        self.assertEqual(
            gltf_column_major(matrix),
            [1.0, 5.0, 9.0, 13.0, 2.0, 6.0, 10.0, 14.0,
             3.0, 7.0, 11.0, 15.0, 4.0, 8.0, 12.0, 16.0],
        )

    def test_transform_point_preserves_identity_and_translation(self):
        matrix = matrix4_from_3x4([
            1.0, 0.0, 0.0, 3.0,
            0.0, 1.0, 0.0, -2.0,
            0.0, 0.0, 1.0, 4.0,
        ])
        self.assertEqual(transform_point(matrix, [1.0, 2.0, 3.0]), [4.0, 0.0, 7.0])


class GlbContainerTests(unittest.TestCase):
    def test_writes_valid_glb_v2_json_and_bin_chunks(self):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "diagnostic.glb"
            binary = bytearray(b"\x01\x02\x03\x04")
            document = {
                "asset": {"version": "2.0", "generator": "test"},
                "scene": 0,
                "scenes": [{"nodes": []}],
            }
            write_glb(document, binary, output)
            data = output.read_bytes()
            magic, version, declared_length = struct.unpack_from("<4sII", data, 0)
            self.assertEqual(magic, b"glTF")
            self.assertEqual(version, 2)
            self.assertEqual(declared_length, len(data))
            json_length, json_type = struct.unpack_from("<I4s", data, 12)
            self.assertEqual(json_type, b"JSON")
            json_start = 20
            parsed = json.loads(data[json_start:json_start + json_length].decode("utf-8"))
            self.assertEqual(parsed["asset"]["version"], "2.0")
            bin_header = json_start + json_length
            bin_length, bin_type = struct.unpack_from("<I4s", data, bin_header)
            self.assertEqual(bin_type, b"BIN\x00")
            self.assertEqual(data[bin_header + 8:bin_header + 8 + 4], b"\x01\x02\x03\x04")
            self.assertEqual(declared_length, bin_header + 8 + bin_length)
            validation = validate_glb_container(output)
            self.assertTrue(validation["valid"])
            self.assertEqual(validation["mesh_count"], 0)
            self.assertEqual(validation["accessor_count"], 0)


if __name__ == "__main__":
    unittest.main()
