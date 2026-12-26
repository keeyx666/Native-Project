from __future__ import annotations

import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_boots100117_static_glb_export import (
    BootsExportError, validate_glb, write_glb,
)


class Boots100117StaticGlbTests(unittest.TestCase):
    def test_accepts_two_static_meshes_without_skins(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "boots.glb"
            document = {
                "asset": {"version": "2.0"},
                "scene": 0,
                "scenes": [{"nodes": [0]}],
                "nodes": [
                    {"name": "root", "children": [1, 2]},
                    {"name": "left", "mesh": 0},
                    {"name": "right", "mesh": 1},
                ],
                "meshes": [
                    {"primitives": [{"attributes": {"POSITION": 0}, "indices": 1}]},
                    {"primitives": [{"attributes": {"POSITION": 2}, "indices": 3}]},
                ],
                "accessors": [{"count": 3}, {"count": 3}, {"count": 3}, {"count": 3}],
            }
            write_glb(document, bytearray(b"\x00\x00\x00\x00"), path)
            result = validate_glb(path)
            self.assertTrue(result["valid"])
            self.assertEqual(result["meshes"], 2)
            self.assertEqual(result["skins"], 0)

    def test_rejects_skin_in_static_preview(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "boots.glb"
            document = {
                "asset": {"version": "2.0"},
                "scene": 0,
                "scenes": [{"nodes": [0]}],
                "nodes": [
                    {"name": "root", "children": [1, 2]},
                    {"name": "left", "mesh": 0, "skin": 0},
                    {"name": "right", "mesh": 1},
                ],
                "meshes": [
                    {"primitives": [{"attributes": {"POSITION": 0}, "indices": 1}]},
                    {"primitives": [{"attributes": {"POSITION": 2}, "indices": 3}]},
                ],
                "skins": [{"joints": [0]}],
                "accessors": [{"count": 3}, {"count": 3}, {"count": 3}, {"count": 3}],
            }
            write_glb(document, bytearray(b"\x00\x00\x00\x00"), path)
            with self.assertRaises(BootsExportError):
                validate_glb(path)


if __name__ == "__main__":
    unittest.main()
