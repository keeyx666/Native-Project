import json
import struct
import tempfile
import unittest
from pathlib import Path

from pes18_match_kit_texture_integrator import (
    IntegrationError,
    SOURCE_SHIRT_NODE,
    integrate_match_glb,
    read_glb,
)


def add_view(doc, blob, data, target=None):
    while len(blob) % 4:
        blob.append(0)
    offset = len(blob)
    blob.extend(data)
    row = {"buffer": 0, "byteOffset": offset, "byteLength": len(data)}
    if target is not None:
        row["target"] = target
    doc.setdefault("bufferViews", []).append(row)
    return len(doc["bufferViews"]) - 1


def add_accessor(doc, view, count, kind, component=5126, minimum=None, maximum=None):
    row = {"bufferView": view, "componentType": component, "count": count, "type": kind}
    if minimum is not None:
        row["min"] = minimum
    if maximum is not None:
        row["max"] = maximum
    doc.setdefault("accessors", []).append(row)
    return len(doc["accessors"]) - 1


def make_glb(doc, blob, path):
    while len(blob) % 4:
        blob.append(0)
    doc.setdefault("buffers", [{}])[0]["byteLength"] = len(blob)
    json_bytes = json.dumps(doc, separators=(",", ":")).encode()
    while len(json_bytes) % 4:
        json_bytes += b" "
    total = 12 + 8 + len(json_bytes) + 8 + len(blob)
    out = bytearray(struct.pack("<III", 0x46546C67, 2, total))
    out += struct.pack("<II", len(json_bytes), 0x4E4F534A) + json_bytes
    out += struct.pack("<II", len(blob), 0x004E4942) + blob
    path.write_bytes(out)


def make_source_shirt(path):
    doc = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": [0]}],
           "nodes": [{"name": SOURCE_SHIRT_NODE, "mesh": 0}],
           "meshes": [{"name": "PES18_100117_SHIRT_OUT_MESH_0", "primitives": []}],
           "materials": [{"name": "neutral"}], "accessors": [], "bufferViews": [], "buffers": [{}]}
    blob = bytearray()
    positions = [(-1.0, 0.0, -0.5), (1.0, 0.0, -0.5), (0.0, 2.0, 0.5), (0.0, 1.0, -0.5)]
    normals = [(0.0, 0.0, 1.0)] * 4
    uvs = [(0.0, 0.0), (1.0, 0.0), (0.5, 1.0), (0.25, 0.5)]
    indices = [0, 1, 2, 0, 2, 3]
    def floats(rows):
        return struct.pack("<" + "f" * (len(rows) * len(rows[0])), *(v for row in rows for v in row))
    pv = add_view(doc, blob, floats(positions), 34962)
    nv = add_view(doc, blob, floats(normals), 34962)
    uvv = add_view(doc, blob, floats(uvs), 34962)
    iv = add_view(doc, blob, struct.pack("<6H", *indices), 34963)
    pa = add_accessor(doc, pv, 4, "VEC3", minimum=[-1, 0, -.5], maximum=[1, 2, .5])
    na = add_accessor(doc, nv, 4, "VEC3")
    uva = add_accessor(doc, uvv, 4, "VEC2", minimum=[0, 0], maximum=[1, 1])
    ia = add_accessor(doc, iv, 6, "SCALAR", component=5123, minimum=[0], maximum=[3])
    doc["meshes"][0]["primitives"] = [{"attributes": {"POSITION": pa, "NORMAL": na, "TEXCOORD_0": uva},
                                       "indices": ia, "material": 0, "mode": 4}]
    make_glb(doc, blob, path)


def make_match_glb(path):
    doc = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": [0]}],
           "nodes": [{"name": "ROOT", "children": [1, 2, 3, 4]},
                     {"name": "player_00_torso", "mesh": 17},
                     {"name": "player_11_torso", "mesh": 18},
                     {"name": "player_00_gk_torso", "mesh": 19},
                     {"name": "player_11_gk_torso", "mesh": 20}],
           "meshes": [{"name": "unused"} for _ in range(17)],
           "materials": [{"name": f"fallback-{i}"} for i in range(4)],
           "accessors": [], "bufferViews": [], "buffers": [{}]}
    blob = bytearray()
    positions = [(-.5, 0.0, -.25), (.5, 0.0, -.25), (.5, .6, .25), (-.5, .6, .25)]
    normals = [(0.0, 0.0, 1.0)] * 4
    indices = [0, 1, 2, 0, 2, 3]
    pv = add_view(doc, blob, struct.pack("<12f", *(v for row in positions for v in row)), 34962)
    nv = add_view(doc, blob, struct.pack("<12f", *(v for row in normals for v in row)), 34962)
    iv = add_view(doc, blob, struct.pack("<6H", *indices), 34963)
    pa = add_accessor(doc, pv, 4, "VEC3", minimum=[-.5, 0, -.25], maximum=[.5, .6, .25])
    na = add_accessor(doc, nv, 4, "VEC3")
    ia = add_accessor(doc, iv, 6, "SCALAR", component=5123, minimum=[0], maximum=[3])
    for index in (17, 18, 19, 20):
        doc["meshes"].append({"name": f"torso-{index}", "primitives": [
            {"attributes": {"POSITION": pa, "NORMAL": na}, "indices": ia,
             "material": index - 17, "mode": 4}]})
    make_glb(doc, blob, path)


def make_test_dds(path, rgb565, mip_count=1):
    # Solid-color 4x4 DXT1 blocks for every mip level in a 4x4 -> 2x2 -> 1x1 chain.
    payload = bytearray()
    for level in range(mip_count):
        payload += struct.pack("<HHI", rgb565, 0, 0)
    data = bytearray(b"DDS ")
    data += struct.pack("<7I", 124, 0x000A1007, 4, 4, 8, 0, mip_count)
    data += b"\0" * (11 * 4)
    data += struct.pack("<8I", 32, 0x4, int.from_bytes(b"DXT1", "little"), 0, 0, 0, 0, 0)
    data += struct.pack("<5I", 0x1000, 0, 0, 0, 0)
    data += payload
    path.write_bytes(data)


class Pes18MatchKitTextureIntegratorTests(unittest.TestCase):
    def test_integrates_uv_shirt_geometry_and_six_club_role_atlases(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            match, shirt = root / "match.glb", root / "shirt.glb"
            output, report = root / "integrated.glb", root / "report.json"
            make_match_glb(match)
            make_source_shirt(shirt)
            textures = {}
            for team_id in (100, 101):
                for role, color in (("p1", 0xF800), ("p2", 0x07E0), ("g1", 0x001F)):
                    texture = root / f"u{team_id:04d}{role}.dds"
                    make_test_dds(texture, color, mip_count=3)
                    textures[(team_id, role)] = texture
            result = integrate_match_glb(match, shirt, textures, output, report)
            self.assertEqual(result["status"], "complete")
            self.assertEqual(len(result["textures"]), 6)
            self.assertEqual(len(result["integrated_torso_meshes"]), 4)
            doc, binary = read_glb(output)
            for mesh_index in (17, 18, 19, 20):
                attrs = doc["meshes"][mesh_index]["primitives"][0]["attributes"]
                self.assertIn("TEXCOORD_0", attrs)
                self.assertEqual(doc["accessors"][attrs["POSITION"]]["count"], 4)
                self.assertEqual(doc["accessors"][attrs["TEXCOORD_0"]]["count"], 4)
            names = {row["name"] for row in doc["materials"]}
            self.assertTrue({
                "KX_PES18_TEAM_100_P1", "KX_PES18_TEAM_100_P2", "KX_PES18_TEAM_100_G1",
                "KX_PES18_TEAM_101_P1", "KX_PES18_TEAM_101_P2", "KX_PES18_TEAM_101_G1",
            }.issubset(names))
            self.assertEqual(len(doc["images"]), 6)
            self.assertEqual(len(doc["textures"]), 6)
            metadata = doc["asset"]["extras"]["pes18KitTextureIntegration"]
            self.assertEqual(metadata["torso_mesh_geometry_vertices"], 4)
            self.assertFalse(metadata["runtime_skinning"])
            self.assertTrue(report.is_file())
            report_data = json.loads(report.read_text(encoding="utf-8"))
            self.assertEqual(report_data["status"], "complete")
            self.assertEqual(len(report_data["textures"]), 6)
            self.assertEqual(
                {row["material_name"] for row in report_data["textures"]},
                {
                    "KX_PES18_TEAM_100_P1", "KX_PES18_TEAM_100_P2", "KX_PES18_TEAM_100_G1",
                    "KX_PES18_TEAM_101_P1", "KX_PES18_TEAM_101_P2", "KX_PES18_TEAM_101_G1",
                },
            )

    def test_requires_all_six_team_role_atlases(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            make_match_glb(root / "match.glb")
            make_source_shirt(root / "shirt.glb")
            textures = {}
            for team_id in (100, 101):
                for role in ("p1", "p2", "g1"):
                    path = root / f"u{team_id}_{role}.dds"
                    make_test_dds(path, 0xF800)
                    textures[(team_id, role)] = path
            del textures[(101, "g1")]
            with self.assertRaisesRegex(IntegrationError, "missing Team-ID/role kit atlases"):
                integrate_match_glb(root / "match.glb", root / "shirt.glb", textures,
                                     root / "out.glb", root / "report.json")

    def test_refuses_invalid_dds_signature(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            match, shirt = root / "match.glb", root / "shirt.glb"
            make_match_glb(match)
            make_source_shirt(shirt)
            textures = {}
            for team_id in (100, 101):
                for role in ("p1", "p2", "g1"):
                    path = root / f"u{team_id}_{role}.dds"
                    make_test_dds(path, 0xF800)
                    textures[(team_id, role)] = path
            textures[(100, "p1")].write_bytes(b"not a DDS")
            with self.assertRaisesRegex(IntegrationError, "not a decoded DDS payload"):
                integrate_match_glb(match, shirt, textures, root / "out.glb", root / "report.json")


if __name__ == "__main__":
    unittest.main(verbosity=2)
