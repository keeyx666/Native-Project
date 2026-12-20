import sys
import struct
import tempfile
import unittest
import zlib
from pathlib import Path

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from dt_cpk_partial_model_material_probe import probe_material_sections, partial_decode

def synthetic_model(mesh_material_rel=52):
    data=bytearray(b"MODEL\0\0\0"+struct.pack(">IHHII",16,0,19,0,0))
    data.extend(struct.pack(">III",12,11,4))
    data.extend(b"\x00"*(11*4))
    struct.pack_into(">I",data,36+4*4,56)
    struct.pack_into(">I",data,36+6*4,96)
    data.extend(b"\x00"*(80-len(data)))
    data.extend(struct.pack(">III",12,1,24))
    mesh=bytearray(24)
    struct.pack_into(">i",mesh,12,mesh_material_rel)
    data.extend(mesh)
    data.extend(b"\x00"*(120-len(data)))
    data.extend(struct.pack(">III",12,1,4))
    data.extend(struct.pack(">I",20))
    data.extend(b"\x00"*(140-len(data)))
    data.extend(b"face_phong\0")
    return bytes(data)

def wrap(data,truncate_checksum=False):
    packed=zlib.compress(data)
    if truncate_checksum: packed=packed[:-4]
    return b"\x01\x10\x01WESYS"+len(packed).to_bytes(4,"big")+len(data).to_bytes(4,"big")+packed

class PartialModelMaterialProbeTests(unittest.TestCase):
    def test_complete_model_material_table(self):
        result=probe_material_sections(synthetic_model())
        self.assertEqual(result["status"],"material_sections_recovered")
        self.assertEqual(result["material_names"],["face_phong"])
        self.assertEqual(result["meshes"][0]["material_name"],"face_phong")

    def test_truncated_model_tail_does_not_recover_missing_sections(self):
        result=probe_material_sections(synthetic_model()[:100])
        self.assertEqual(result["status"],"material_sections_unavailable")

    def test_invalid_mesh_material_pointer_is_rejected(self):
        result=probe_material_sections(synthetic_model(mesh_material_rel=56))
        self.assertEqual(result["status"],"material_sections_unavailable")
        self.assertEqual(result["error"],"mesh_material_pointer_outside_section6")

    def test_incomplete_zlib_can_never_be_called_fully_valid(self):
        data=synthetic_model()
        decoded,meta=partial_decode(wrap(data,truncate_checksum=True))
        self.assertFalse(meta["zlib_eof"])
        self.assertEqual(probe_material_sections(decoded)["status"],"material_sections_recovered")

if __name__=="__main__":
    unittest.main()
