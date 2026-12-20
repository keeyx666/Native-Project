import sys
import tempfile
import unittest
import zlib
from pathlib import Path

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_package_xml_prefix_provenance import strict_wesys_xml, inspect_package

def wrap_xml(data):
    packed=zlib.compress(data)
    return b"\x01\x10\x01WESYS"+len(packed).to_bytes(4,"big")+len(data).to_bytes(4,"big")+packed

class FacePackageXmlPrefixTests(unittest.TestCase):
    def test_strict_xml_wesys_decode(self):
        xml=b'<config><model type="face_neck" path="./face_high_*.model" material="./face.mtl"/></config>'
        root,meta=strict_wesys_xml(wrap_xml(xml))
        self.assertEqual(meta["status"],"strict_xml_complete")
        self.assertEqual(root.find("model").attrib["type"],"face_neck")

    def test_truncated_xml_stream_is_not_accepted(self):
        raw=wrap_xml(b'<config/>')[:-4]
        root,meta=strict_wesys_xml(raw)
        self.assertIsNone(root)
        self.assertNotEqual(meta["status"],"strict_xml_complete")

    def test_package_declarations_resolve_local_model_and_material(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            folder=root/"cpk_001/common/character0/model/character/face/real/1234"
            folder.mkdir(parents=True)
            (folder/"face_high_x360.model").write_bytes(b"placeholder")
            (folder/"face.mtl").write_bytes(b"placeholder")
            xml=b'<config><model level="0" type="face_neck" path="./face_high_*.model" material="./face.mtl"/></config>'
            (folder/"face.xml").write_bytes(wrap_xml(xml))
            row=inspect_package(folder/"face.xml",root)
        self.assertEqual(row["package"],"cpk_001")
        self.assertEqual(row["player_id"],"1234")
        self.assertEqual(row["model_declarations"][0]["resolved_count"],1)
        self.assertEqual(row["model_declarations"][0]["material_status"],"local_present")

    def test_external_shared_material_is_not_misclassified_as_local(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            folder=root/"cpk_002/common/character0/model/character/face/real/2137"
            folder.mkdir(parents=True)
            (folder/"oral_x360.model").write_bytes(b"placeholder")
            xml=b'<config><model type="mouth" path="./oral_*.model" material="model/character/face/common/mouth.mtl"/></config>'
            (folder/"face.xml").write_bytes(wrap_xml(xml))
            row=inspect_package(folder/"face.xml",root)
        self.assertEqual(row["model_declarations"][0]["resolved_count"],1)
        self.assertEqual(row["model_declarations"][0]["material_status"],"external_shared_reference")

if __name__=="__main__":
    unittest.main()
