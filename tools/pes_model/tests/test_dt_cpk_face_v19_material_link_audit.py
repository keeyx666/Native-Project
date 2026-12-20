import sys
import unittest
import zlib
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_material_link_audit import decode_asset_wrapper, parse_material_xml


def wrap(data):
    packed = zlib.compress(data)
    return b"\x01\x10\x01WESYS" + len(packed).to_bytes(4, "big") + len(data).to_bytes(4, "big") + packed


class FaceV19MaterialLinkAuditTests(unittest.TestCase):
    def test_strict_mtl_wrapper_decode(self):
        data = b'<materialset><material name="face_phong" shader="Wrinkle" /></materialset>'
        self.assertEqual(decode_asset_wrapper(wrap(data), "fixture"), data)

    def test_parse_material_and_sampler_paths(self):
        data = b'<materialset><material name="face_phong" shader="Wrinkle"><sampler name="DiffuseMap" path="./face.dds" srgb="1" /></material></materialset>'
        result = parse_material_xml(data)
        self.assertEqual(result["materials"][0]["name"], "face_phong")
        self.assertEqual(result["materials"][0]["samplers"][0]["path"], "./face.dds")

    def test_reject_duplicate_material_names(self):
        data = b'<materialset><material name="x"/><material name="x"/></materialset>'
        with self.assertRaisesRegex(ValueError, "duplicate"):
            parse_material_xml(data)


if __name__ == "__main__":
    unittest.main()
