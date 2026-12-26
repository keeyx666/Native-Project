import base64
import unittest

from tools.pes_model.pes18_stadium_materials import (
    embed_diffuse_materials,
    parse_mtl_text,
)


ONE_PIXEL_PNG = base64.b64decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/bWQAAAAASUVORK5CYII="
)


class Pes18StadiumMaterialsTests(unittest.TestCase):
    def setUp(self):
        self.mtl = """<materialset>
          <material name="opaque" shader="LightMapG3">
            <sampler name="DiffuseMap" path="./texture/common/dm00.dds" srgb="1" uaddr="wrap" vaddr="wrap" />
            <sampler name="LightMap" path="./texture/df/lm00.dds" srgb="0" />
            <sampler name="MaskMap" path="./texture/common/weather_lbm_lm.dds" srgb="0" />
            <sampler name="DecalMap" path="./texture/common/line_alp.dds" srgb="0" />
            <state name="alphablend" value="0" />
            <state name="alphatest" value="0" />
            <state name="twosided" value="0" />
          </material>
          <material name="overlay" shader="LightMapG3">
            <sampler name="DiffuseMap" path="./texture/common/dma00.dds" srgb="1" uaddr="clamp" vaddr="wrap" />
            <state name="alphablend" value="1" />
            <state name="alphatest" value="0" />
            <state name="twosided" value="1" />
          </material>
          <material name="no_texture" shader="LightMapG3">
            <sampler name="DiffuseMap" path="%SYS_ZERO" srgb="1" />
            <state name="alphablend" value="0" />
            <state name="alphatest" value="0" />
            <state name="twosided" value="0" />
          </material>
        </materialset>"""
        self.materials = parse_mtl_text(self.mtl)

    def test_parses_material_names_samplers_and_states(self):
        self.assertEqual(set(self.materials), {"opaque", "overlay", "no_texture"})
        self.assertEqual(self.materials["opaque"]["samplers"]["DiffuseMap"]["path"], "./texture/common/dm00.dds")
        self.assertEqual(self.materials["overlay"]["states"]["alphablend"], "1")

    def test_embeds_unique_diffuse_textures_and_assigns_materials_per_mesh(self):
        document = {
            "meshes": [
                {"primitives": [{"attributes": {}, "indices": 0, "extras": {}}]},
                {"primitives": [{"attributes": {}, "indices": 1, "extras": {}}]},
                {"primitives": [{"attributes": {}, "indices": 2, "extras": {}}]},
            ],
            "bufferViews": [],
            "extras": {"limitations": []},
        }
        loaded = []

        def texture_loader(path):
            loaded.append(path)
            return ONE_PIXEL_PNG

        binary, report = embed_diffuse_materials(
            document, b"", ["opaque", "overlay", "no_texture"], self.materials, texture_loader
        )
        self.assertEqual(len(binary) % 4, 0)
        self.assertEqual(report["material_count"], 3)
        self.assertEqual(report["mesh_material_assignment_count"], 3)
        self.assertEqual(report["unique_diffuse_texture_count"], 2)
        self.assertEqual(len(loaded), 2)
        self.assertEqual([m["primitives"][0]["material"] for m in document["meshes"]], [0, 1, 2])
        self.assertEqual(document["materials"][1]["alphaMode"], "BLEND")
        self.assertTrue(document["materials"][1]["doubleSided"])
        self.assertNotIn("baseColorTexture", document["materials"][2]["pbrMetallicRoughness"])
        self.assertEqual(document["meshes"][0]["primitives"][0]["extras"]["source_material_name"], "opaque")
        self.assertEqual(len(document["images"]), 2)
        self.assertEqual(len(document["textures"]), 2)
        self.assertEqual(
            document["materials"][0]["extras"]["source_other_maps"]["DecalMap"],
            "./texture/common/line_alp.dds",
        )
        self.assertIn("DecalMap", report["materials"][0]["other_maps"])
        self.assertIn("DecalMap", document["extras"]["limitations"][-1])

    def test_rejects_missing_material_assignments(self):
        with self.assertRaisesRegex(ValueError, "unresolved MTL materials"):
            embed_diffuse_materials(
                {"meshes": [{"primitives": [{"extras": {}}]}]},
                b"",
                ["missing"],
                self.materials,
                lambda path: ONE_PIXEL_PNG,
            )

    def test_rejects_mismatch_between_meshes_and_material_assignments(self):
        with self.assertRaisesRegex(ValueError, "count does not match"):
            embed_diffuse_materials(
                {"meshes": []}, b"", ["opaque"], self.materials, lambda path: ONE_PIXEL_PNG
            )


if __name__ == "__main__":
    unittest.main()
