import sys
import tempfile
import unittest
import zlib
import json
from contextlib import redirect_stdout
from io import StringIO
from unittest.mock import patch
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_dif_v5_structure import inspect_dif, decode_face_xml, main

def make_dif():
    b=bytearray(0x3c0)
    b[:4]=b"FACE"; b[4:8]=(5).to_bytes(4,"big")
    b[0x48:0x4c]=(33).to_bytes(4,"big")
    b[0x4c:0x50]=(6).to_bytes(4,"big")
    offsets=[0xf0+16*i for i in range(33)]+[0x300+32*i for i in range(6)]
    for i,off in enumerate(offsets):
        b[0x50+4*i:0x54+4*i]=off.to_bytes(4,"big")
    for i in range(33):
        off=0xf0+16*i
        b[off:off+12]=__import__("struct").pack(">3f",float(i),float(i+1),float(i+2))
    pattern=__import__("struct").pack(">8f",0,0,0,1,1,1,0,0)
    for i in range(6): b[0x300+32*i:0x320+32*i]=pattern
    return bytes(b)

def wrap_xml(dif):
    import base64
    xml=("<config><dif>"+base64.b64encode(dif).decode()+"</dif></config>").encode()
    packed=zlib.compress(xml)
    return b"\x01\x10\x01WESYS"+len(packed).to_bytes(4,"big")+len(xml).to_bytes(4,"big")+packed

class FaceDifV5StructureTests(unittest.TestCase):
    def test_observed_v5_layout(self):
        result=inspect_dif(make_dif())
        self.assertEqual(result["directory"]["group_a_record_count"],33)
        self.assertEqual(result["directory"]["fixed_block_count"],6)
        self.assertEqual(result["group_a_records"]["finite_triplet_count"],33)
        self.assertTrue(result["fixed_blocks"]["all_match_observed_constant_pattern"])

    def test_strict_face_xml_wrapper_decode(self):
        dif=make_dif()
        self.assertEqual(decode_face_xml(wrap_xml(dif)),dif)

    def test_wrong_total_size_rejected(self):
        with self.assertRaisesRegex(ValueError,"size mismatch"):
            inspect_dif(make_dif()[:-1])

    def test_offset_directory_corruption_rejected(self):
        b=bytearray(make_dif()); b[0x50:0x54]=(0xF1).to_bytes(4,"big")
        with self.assertRaisesRegex(ValueError,"offset directory"):
            inspect_dif(bytes(b))

    def test_non_finite_triplet_value_rejected(self):
        b=bytearray(make_dif()); b[0xf0:0xf4]=bytes.fromhex("7f800000")
        with self.assertRaisesRegex(ValueError,"invalid float"):
            inspect_dif(bytes(b))

    def test_changed_constant_block_is_reported_not_assigned_semantics(self):
        b=bytearray(make_dif()); b[0x300:0x304]=bytes.fromhex("3f800000")
        result=inspect_dif(bytes(b))
        self.assertFalse(result["fixed_blocks"]["all_match_observed_constant_pattern"])


    def test_report_aggregates_triplet_variation_without_semantic_axis_names(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)/"input"; root.mkdir()
            out=Path(tmp)/"report.json"
            first=make_dif()
            second=bytearray(first)
            second[0xf0:0xfc]=__import__("struct").pack(">3f",9.0,8.0,7.0)
            (root/"one").mkdir(); (root/"two").mkdir()
            (root/"one"/"face.xml").write_bytes(wrap_xml(first))
            (root/"two"/"face.xml").write_bytes(wrap_xml(bytes(second)))
            with patch("sys.argv",["audit",str(root),"--output",str(out)]), redirect_stdout(StringIO()):
                main()
            report=json.loads(out.read_text())
        summary=report["summary"]
        self.assertEqual(summary["face_xml_count"],2)
        self.assertEqual(summary["triplet_component_statistics"][0]["value_count"],66)
        self.assertEqual(summary["triplet_slot_variation"][0]["unique_triplet_count"],2)
        self.assertEqual(summary["slots_unique_across_all_samples"],1)
        self.assertEqual(summary["samples_with_first_three_header_words_equal"],2)
        self.assertEqual(summary["header_word_statistics"][3]["zero_word_count"],2)
        self.assertNotIn("axis",json.dumps(summary).lower())

if __name__=="__main__":
    unittest.main()
