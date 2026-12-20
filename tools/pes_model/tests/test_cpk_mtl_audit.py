import sys
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cpk_audit_mtl_texture_dependencies import material_records, resolve_toc_reference


class CpkMtlAuditTests(unittest.TestCase):
    def test_case_insensitive_toc_resolution_is_unique(self):
        toc = {"common/character1/model/character/face/common/EyeOcclusion01.DDS": {}}
        candidates, matches, status = resolve_toc_reference(
            "common/character1/model/character/face/common/face.mtl",
            "./EyeOcclusion01.dds", toc)
        self.assertIn("common/character1/model/character/face/common/EyeOcclusion01.dds", candidates)
        self.assertEqual(matches, ["common/character1/model/character/face/common/EyeOcclusion01.DDS"])
        self.assertEqual(status, "resolved_case_insensitive_path")

    def test_root_relative_model_path_resolves_from_character1_root(self):
        toc = {"common/character1/model/character/face/common/EyeOcclusion00.DDS": {}}
        _, matches, status = resolve_toc_reference(
            "common/character1/model/character/face/montage/facial.mtl",
            "model/character/face/common/EyeOcclusion00.dds", toc)
        self.assertEqual(matches, ["common/character1/model/character/face/common/EyeOcclusion00.DDS"])
        self.assertEqual(status, "resolved_case_insensitive_path")

    def test_sampler_remains_attached_to_declaring_material(self):
        root = ET.fromstring("""<materials>
          <material name="eyeocclusion_lambert" shader="Overlay">
            <state name="alphablend" value="1"/>
            <sampler name="DiffuseMap" path="./EyeOcclusion01.dds" srgb="1"/>
          </material>
          <material name="eyelash_mat" shader="Constant">
            <sampler name="DiffuseMap" path="face_eyelash.dds"/>
          </material>
        </materials>""")
        rows = material_records(root)
        self.assertEqual(rows[0]["name"], "eyeocclusion_lambert")
        self.assertEqual(rows[0]["shader"], "Overlay")
        self.assertEqual(rows[0]["samplers"][0]["attributes"]["path"], "./EyeOcclusion01.dds")
        self.assertEqual(rows[1]["name"], "eyelash_mat")
        self.assertEqual(rows[1]["samplers"][0]["attributes"]["path"], "face_eyelash.dds")

    def test_ambiguous_casefold_match_is_not_guessed(self):
        toc = {
            "x/EyeOcclusion00.DDS": {},
            "x/Eyeocclusion00.dds": {},
        }
        _, matches, status = resolve_toc_reference("x/facial.mtl", "EyeOcclusion00.dds", toc)
        self.assertEqual(len(matches), 2)
        self.assertEqual(status, "ambiguous_case_insensitive_path")


if __name__ == "__main__":
    unittest.main()
