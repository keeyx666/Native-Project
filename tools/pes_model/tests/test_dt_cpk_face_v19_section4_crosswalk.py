import sys, tempfile, unittest, zlib, struct, json
from pathlib import Path
from contextlib import redirect_stdout
from io import StringIO
from unittest.mock import patch
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_section4_crosswalk import decode_wesys, inspect_payload, main


def make_payload():
    b=bytearray(188848)
    b[:8]=b"MODEL\0\0\0"
    struct.pack_into(">I",b,8,0x10)
    struct.pack_into(">H",b,14,19)
    struct.pack_into(">III",b,0x18,12,11,4)
    bases=[0x50,0xAF4,0x2DB40,0x2DBE0,0x2DC94,0x2DE20,0x2E0F0,0x2E16C,0x2E144,0x2E150,0x2E15C]
    for i,base in enumerate(bases): struct.pack_into(">I",b,0x24+4*i,base-0x18)
    struct.pack_into(">I",b,0x270,0x7F0)
    struct.pack_into(">III",b,0xAF4,12,4,20)
    rows=[(1,0x1A0,0x250,0,0x5C),(1,0x274,0x2E8,0,0xB0),(1,0x30C,0x380,0,0x100),(1,0x3A4,0x454,0,0x150)]
    for i,row in enumerate(rows): struct.pack_into(">5I",b,0xB00+20*i,*row)
    struct.pack_into(">III",b,0x2DC94,12,4,24)
    reltargets=[0xB0C,0xB38,0xB64,0xB90]
    f1=[0x6C,0x7C,0x8C,0x9C]
    f2=[0xAC,0xD8,0x104,0x130]
    f3=[0x468,0x46C,0x470,0x474]
    f5=[0x15C,0x168,0x174,0x180]
    for i in range(4):
        st=0x2DCA0+24*i
        struct.pack_into(">6I",b,st,(reltargets[i]-st)&0xffffffff,f1[i],f2[i],f3[i],0,f5[i])
    struct.pack_into(">III",b,0x2DE20,12,40,4)
    bone_names=[f"bone_{i:02d}" for i in range(40)]
    pos=0x2DECC
    for i,name in enumerate(bone_names):
        struct.pack_into(">I",b,0x2DE2C+4*i,pos-0x2DE20)
        raw=name.encode()+b"\0"; b[pos:pos+len(raw)]=raw; pos+=len(raw)
    struct.pack_into(">III",b,0x2E0F0,12,4,4)
    mats=["face_phong","eyelash_mat","eyeocclusion_lambert","head_phong"]
    pos=0x2E10C
    for i,name in enumerate(mats):
        struct.pack_into(">I",b,0x2E0FC+4*i,pos-0x2E0F0)
        raw=name.encode()+b"\0"; b[pos:pos+len(raw)]=raw; pos+=len(raw)
    for block,start in enumerate([0x84C,0x8A0,0x8F0,0x940]):
        struct.pack_into(">20f",b,start,*[float(block*20+j+1) for j in range(20)])
    for off in [0x89C,0x8C8,0x8F4,0x920]:
        struct.pack_into(">4f",b,off,1.0,2.0,3.0,4.0)
    for off in [0xC58,0xC5C,0xC60,0xC64]: struct.pack_into(">I",b,off,0x12340000+off)
    return bytes(b)


def wrap(data):
    comp=zlib.compress(data)
    return b"\x01\x10\x01WESYS"+len(comp).to_bytes(4,"big")+len(data).to_bytes(4,"big")+comp


class FaceV19Section4CrosswalkTests(unittest.TestCase):
    def test_strict_wrapper_and_section_crosswalk(self):
        payload=make_payload()
        self.assertEqual(decode_wesys(wrap(payload)),payload)
        result=inspect_payload(payload)
        self.assertEqual(result["section5_bone_names"]["unique_count"],40)
        self.assertEqual(result["section6_material_names"]["names"],
                         ["face_phong","eyelash_mat","eyeocclusion_lambert","head_phong"])
        self.assertEqual(result["section4"]["field1_targets_16_byte_stride"]["stride_bytes"],16)
        self.assertEqual(result["section4"]["field5_targets_12_byte_stride"]["stride_bytes"],12)

    def test_candidate_c_windows_are_five_by_sixteen_bytes(self):
        result=inspect_payload(make_payload())
        c=result["candidate_C_80_byte_windows"]
        self.assertEqual(c["float32_values_per_window"],20)
        self.assertEqual(c["inter_window_gaps_bytes"],[4,0,0])

    def test_section4_field1_must_match_c0_records(self):
        b=bytearray(make_payload())
        struct.pack_into(">I",b,0x2DCA0+4,0x70)
        with self.assertRaisesRegex(ValueError,"field1 does not map"):
            inspect_payload(bytes(b))

    def test_section4_field5_stride_must_be_twelve(self):
        b=bytearray(make_payload())
        struct.pack_into(">I",b,0x2DCA0+20,0x160)
        with self.assertRaisesRegex(ValueError,"four contiguous 12-byte"):
            inspect_payload(bytes(b))

    def test_invalid_bone_name_offset_rejected(self):
        b=bytearray(make_payload())
        struct.pack_into(">I",b,0x2DE2C,0xffffffff)
        with self.assertRaisesRegex(ValueError,"string pointer out of bounds"):
            inspect_payload(bytes(b))

    def test_non_finite_field1_float_rejected(self):
        b=bytearray(make_payload())
        b[0x85C:0x860]=bytes.fromhex("7f800000")
        with self.assertRaisesRegex(ValueError,"non-finite float"):
            inspect_payload(bytes(b))

    def test_workflow_reports_supported_and_rejected_models(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp); a=root/"a"; c=root/"c"; a.mkdir(); c.mkdir()
            (a/"face_high_x360.model").write_bytes(wrap(make_payload()))
            (c/"face_high_x360.model").write_bytes(b"bad")
            out=root/"report.json"
            with patch("sys.argv",["audit",str(root),"--output",str(out)]),redirect_stdout(StringIO()): main()
            report=json.loads(out.read_text())
        self.assertEqual(report["summary"]["face_high_model_files"],2)
        self.assertEqual(report["summary"]["strictly_audited_count"],1)
        self.assertEqual(report["summary"]["not_supported_complete_sample_count"],1)

if __name__=="__main__": unittest.main()
