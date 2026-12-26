import struct
import unittest

from tools.pes_model.pes18_player_boots_audit import (
    BootsAuditError,
    find_boots_model_code,
    parse_boots_list_payload,
    parse_boots_mtl,
    parse_boots_edit_mtl,
    summarize_edit_boot_model,
    validate_dds_mip_chain,
)


def make_mtl(code=2011):
    return f'''<materialset>
    <material name="Boots_Game_mat" shader="Boots">
      <sampler name="DiffuseMap" path="./k{code:04d}_c.dds" srgb="1"/>
      <sampler name="NormalMap" path="./k{code:04d}_n.dds" srgb="0"/>
      <sampler name="SpecularMap" path="./k{code:04d}_sr.dds" srgb="1"/>
      <sampler name="Stain" path="model/character/boots/boots_stain_g.dds" srgb="1"/>
    </material>
    <material name="Boots_Game_Alpha_mat" shader="Boots">
      <sampler name="DiffuseMap" path="./k{code:04d}_c.dds" srgb="1"/>
      <sampler name="NormalMap" path="./k{code:04d}_n.dds" srgb="0"/>
      <sampler name="SpecularMap" path="./k{code:04d}_sr.dds" srgb="1"/>
      <sampler name="Stain" path="model/character/boots/boots_stain_g.dds" srgb="1"/>
    </material></materialset>'''.encode()


def make_dxt3_dds(width=4, height=4, mip_count=1):
    sizes = []
    w, h = width, height
    for _ in range(mip_count):
        sizes.append(max(1, (w + 3) // 4) * max(1, (h + 3) // 4) * 16)
        w, h = max(1, w // 2), max(1, h // 2)
    payload = bytes(sum(sizes))
    header = bytearray(128)
    header[:4] = b"DDS "
    struct.pack_into("<7I", header, 4, 124, 0x0002100F, height, width, len(payload), 0, mip_count)
    struct.pack_into("<I", header, 76, 32)
    struct.pack_into("<I", header, 80, 4)
    header[84:88] = b"DXT3"
    return bytes(header) + payload


def make_dxt5_dds(width=4, height=4, mip_count=1):
    sizes = []
    w, h = width, height
    for _ in range(mip_count):
        sizes.append(max(1, (w + 3) // 4) * max(1, (h + 3) // 4) * 16)
        w, h = max(1, w // 2), max(1, h // 2)
    payload = bytes(sum(sizes))
    header = bytearray(128)
    header[:4] = b"DDS "
    struct.pack_into("<7I", header, 4, 124, 0x0002100F, height, width, len(payload), 0, mip_count)
    struct.pack_into("<I", header, 76, 32)
    struct.pack_into("<I", header, 80, 4)
    header[84:88] = b"DXT5"
    return bytes(header) + payload


class BootsEditModelTests(unittest.TestCase):
    def test_unskinned_edit_model_is_reported_without_inventing_rig(self):
        report = summarize_edit_boot_model({
            "validated": True,
            "model_version": 19,
            "bone_names": [],
            "bone_matrix_count": 0,
            "geometry_count": 2,
            "mesh_count": 2,
            "geometries": [
                {"vertex_count": 900, "triangle_count": 1200,
                 "skinning_present": False, "skinning_descriptor_status": "not_present"},
                {"vertex_count": 80, "triangle_count": 60,
                 "skinning_present": False, "skinning_descriptor_status": "not_present"},
            ],
            "meshes": [
                {"geometry_index": 0, "bone_group_size": None, "material_pointer_nonzero": True},
                {"geometry_index": 1, "bone_group_size": None, "material_pointer_nonzero": True},
            ],
        }, {"records": [{"index": 0, "name": "sk_foot_l", "parent_index": -1}]})
        self.assertEqual(report["rig_status"], "unskinned_edit_mesh_candidate")
        self.assertFalse(report["has_active_skin_weights"])
        self.assertEqual(report["geometry_count"], 2)
        self.assertFalse(report["gates"]["rigid_foot_joint_attachment_verified"])
        self.assertFalse(report["gates"]["production_asset_approved"])

    def test_invalid_edit_model_is_rejected(self):
        with self.assertRaises(BootsAuditError):
            summarize_edit_boot_model({"validated": False, "model_version": 18}, {"records": []})


class BootsListTests(unittest.TestCase):
    def test_player_100117_maps_to_folder_code_2011(self):
        payload = struct.pack(">IHH", 16, 61, 0) + struct.pack(">IHH", 100117, 2011, 0)
        table = parse_boots_list_payload(payload)
        self.assertEqual(table["record_count"], 2)
        self.assertEqual(find_boots_model_code(table, 100117), {
            "player_id": 100117, "boots_model_code": 2011, "reserved": 0
        })

    def test_unsorted_or_duplicate_player_ids_rejected(self):
        payload = struct.pack(">IHH", 100117, 2011, 0) + struct.pack(">IHH", 16, 61, 0)
        with self.assertRaises(BootsAuditError):
            parse_boots_list_payload(payload)

    def test_nonzero_reserved_field_rejected(self):
        payload = struct.pack(">IHH", 100117, 2011, 1)
        with self.assertRaises(BootsAuditError):
            parse_boots_list_payload(payload)

    def test_non_multiple_of_eight_rejected(self):
        with self.assertRaises(BootsAuditError):
            parse_boots_list_payload(b"1234567")


class BootsMaterialTests(unittest.TestCase):
    def test_game_material_variants_map_expected_samplers(self):
        report = parse_boots_mtl(make_mtl(), 2011)
        self.assertEqual(report["material_count"], 2)
        self.assertTrue(report["game_materials_present"])
        self.assertEqual(report["expected_local_texture_paths"]["DiffuseMap"], "./k2011_c.dds")
        self.assertEqual(report["shared_stain_paths"], ["model/character/boots/boots_stain_g.dds"])

    def test_wrong_model_texture_reference_rejected(self):
        with self.assertRaises(BootsAuditError):
            parse_boots_mtl(make_mtl(4011), 2011)


def make_edit_mtl(code=2011):
    base = f"ek{code:04d}"
    inner = f"ek{code:04d}i"
    def material(name, prefix, alpha=False):
        return f'''<material name="{name}" shader="Boots">
        <sampler name="DiffuseMap" path="./{prefix}_c.dds" srgb="1"/>
        <sampler name="NormalMap" path="./{prefix}_n.dds" srgb="0"/>
        <sampler name="SpecularMap" path="./{prefix}_sr.dds" srgb="1"/>
        <state name="alphablend" value="{1 if alpha else 0}"/>
        <state name="twosided" value="{1 if alpha else 0}"/>
        </material>'''
    return ("<materialset>"
            + material("Boots_Edit_mat", base)
            + material("Boots_Inner_Edit_mat", inner)
            + material("Boots_Edit_Alpha_mat", base, True)
            + "</materialset>").encode("utf-8")


class BootsEditMaterialTests(unittest.TestCase):
    def test_edit_material_references_all_six_original_texture_roles(self):
        report = parse_boots_edit_mtl(make_edit_mtl(), 2011)
        self.assertTrue(report["material_variants_present"])
        self.assertEqual(report["material_count"], 3)
        self.assertEqual(len(report["expected_texture_paths"]), 6)
        self.assertIn("./ek2011i_n.dds", report["expected_texture_paths"])
        self.assertIn("./ek2011_sr.dds", report["expected_texture_paths"])

    def test_edit_material_rejects_wrong_runtime_id_texture(self):
        with self.assertRaisesRegex(BootsAuditError, "expected"):
            parse_boots_edit_mtl(make_edit_mtl(4011), 2011)


class BootsDdsTests(unittest.TestCase):
    def test_complete_dxt5_mips_valid(self):
        report = validate_dds_mip_chain(make_dxt5_dds(512, 256, 10))
        self.assertEqual(report["fourcc"], "DXT5")
        self.assertEqual(report["width"], 512)
        self.assertEqual(report["height"], 256)
        self.assertEqual(report["mip_count"], 10)
        self.assertTrue(report["mip_payload_exact"])

    def test_complete_dxt3_mips_valid(self):
        report = validate_dds_mip_chain(make_dxt3_dds(512, 256, 10))
        self.assertEqual(report["fourcc"], "DXT3")
        self.assertEqual(report["width"], 512)
        self.assertEqual(report["height"], 256)
        self.assertEqual(report["mip_count"], 10)
        self.assertTrue(report["mip_payload_exact"])

    def test_truncated_mip_payload_rejected(self):
        with self.assertRaises(BootsAuditError):
            validate_dds_mip_chain(make_dxt5_dds()[:-1])


if __name__ == "__main__":
    unittest.main()
