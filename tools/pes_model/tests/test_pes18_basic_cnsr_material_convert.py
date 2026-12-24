import struct
import unittest
from tools.pes_model.pes18_basic_cnsr_material_convert import (
    ConvertError, decode_dxt1, decode_dxt5, parse_dds, parse_mtl, verify_png,
)

def fake_dds(fourcc, block, mips=1):
    size=8 if fourcc==b"DXT1" else 16
    payload=bytearray(block); w=h=4
    for _ in range(1,mips):
        w,h=max(1,w//2),max(1,h//2)
        payload.extend(bytes(max(1,(w+3)//4)*max(1,(h+3)//4)*size))
    header=bytearray(128); header[:4]=b"DDS "
    struct.pack_into("<7I",header,4,124,0x0002100F,4,4,len(payload),0,mips)
    struct.pack_into("<I",header,76,32); struct.pack_into("<I",header,80,4)
    header[84:88]=fourcc
    return bytes(header+payload)

class DxtTests(unittest.TestCase):
    def test_dxt1_red(self):
        p=decode_dxt1(struct.pack("<HHI",0xF800,0x07E0,0))
        self.assertEqual(len(p),16); self.assertEqual(p[0],(255,0,0,255))
    def test_dxt1_transparency(self):
        p=decode_dxt1(struct.pack("<HHI",0,0xFFFF,0xFFFFFFFF))
        self.assertEqual(p[0][3],0)
    def test_dxt5_alpha(self):
        b=bytes([200,10])+bytes(6)+struct.pack("<HHI",0xF800,0x07E0,0)
        self.assertEqual(decode_dxt5(b)[0],(255,0,0,200))
    def test_mips_valid_and_png_reopens(self):
        d=fake_dds(b"DXT1",struct.pack("<HHI",0xF800,0x07E0,0),3)
        info,png=parse_dds(d)
        self.assertEqual(info["mip_count"],3)
        self.assertEqual(verify_png(png)["dimensions"],[4,4])
    def test_bad_mip_payload(self):
        with self.assertRaises(ConvertError): parse_dds(fake_dds(b"DXT1",bytes(8))+b"x")
    def test_unsupported_format(self):
        with self.assertRaises(ConvertError): parse_dds(fake_dds(b"DXT1",bytes(8)).replace(b"DXT1",b"DX10"))

class MtlTests(unittest.TestCase):
    def test_basic_cnsr_mapping(self):
        x=b'''<materialset><material name="playersuit" shader="Basic_CNSR">
        <sampler name="DiffuseMap" path="./playersuit_bsm.dds" srgb="1"/>
        <sampler name="NormalMap" path="./playersuit_nrm.dds" srgb="0"/>
        <sampler name="RoughnessMap" path="./playersuit_rgm.dds" srgb="1"/>
        <sampler name="SpecularMap" path="./playersuit_spe.dds" srgb="0"/>
        </material></materialset>'''
        r=parse_mtl(x)
        self.assertEqual(r["shader"],"Basic_CNSR")
        self.assertEqual(len(r["samplers"]),4)
        self.assertEqual(r["samplers"]["RoughnessMap"]["srgb"],"1")
    def test_roughness_srgb_omission_is_preserved_not_guessed(self):
        x=b'''<materialset><material name="playersuit" shader="Basic_CNSR">
        <sampler name="DiffuseMap" path="./playersuit_bsm.dds" srgb="1"/>
        <sampler name="NormalMap" path="./playersuit_nrm.dds" srgb="0"/>
        <sampler name="RoughnessMap" path="./playersuit_rgm.dds"/>
        <sampler name="SpecularMap" path="./playersuit_spe.dds" srgb="0"/>
        </material></materialset>'''
        r=parse_mtl(x)
        self.assertNotIn("srgb",r["samplers"]["RoughnessMap"])

    def test_reject_path_traversal(self):
        x=b'''<materialset><material name="p" shader="Basic_CNSR">
        <sampler name="DiffuseMap" path="../../playersuit_bsm.dds" srgb="1"/>
        <sampler name="NormalMap" path="playersuit_nrm.dds" srgb="0"/>
        <sampler name="RoughnessMap" path="playersuit_rgm.dds" srgb="0"/>
        <sampler name="SpecularMap" path="playersuit_spe.dds" srgb="0"/>
        </material></materialset>'''
        with self.assertRaises(ConvertError): parse_mtl(x)
    def test_declared_srgb_flag_must_be_zero_or_one(self):
        x=b'''<materialset><material name="p" shader="Basic_CNSR">
        <sampler name="DiffuseMap" path="playersuit_bsm.dds" srgb="1"/>
        <sampler name="NormalMap" path="playersuit_nrm.dds" srgb="0"/>
        <sampler name="RoughnessMap" path="playersuit_rgm.dds" srgb="2"/>
        <sampler name="SpecularMap" path="playersuit_spe.dds" srgb="0"/>
        </material></materialset>'''
        with self.assertRaises(ConvertError): parse_mtl(x)

    def test_wrong_shader_rejected(self):
        x=b'''<materialset><material name="p" shader="PBR">
        <sampler name="DiffuseMap" path="playersuit_bsm.dds" srgb="1"/>
        <sampler name="NormalMap" path="playersuit_nrm.dds" srgb="0"/>
        <sampler name="RoughnessMap" path="playersuit_rgm.dds" srgb="0"/>
        <sampler name="SpecularMap" path="playersuit_spe.dds" srgb="0"/>
        </material></materialset>'''
        with self.assertRaises(ConvertError): parse_mtl(x)

if __name__=="__main__": unittest.main()
