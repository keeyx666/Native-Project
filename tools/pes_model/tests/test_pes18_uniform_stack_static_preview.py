import tempfile, unittest
from pathlib import Path
from tools.pes_model.pes18_uniform_stack_static_preview import append_model,bounds,read_glb,validate,write_glb,remove_generic_playersuit_mesh,PARTS

class UniformStackPreviewTests(unittest.TestCase):
 def base(self,root):
  p=root/"base.glb"
  write_glb({"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"name":"ROOT","children":[]}],"meshes":[],"materials":[],"bufferViews":[],"accessors":[],"skins":[]},bytearray(),p)
  return p
 def test_bounds_preserve_source_coordinates(self):
  self.assertEqual(bounds([[-1,0,.5],[2,3,-.5]]),([-1.0,0.0,-.5],[2.0,3.0,.5]))
 def test_empty_bounds_rejected(self):
  with self.assertRaisesRegex(ValueError,"empty positions"):bounds([])
 def test_static_mesh_has_no_fake_skin_attributes(self):
  with tempfile.TemporaryDirectory() as d:
   root=Path(d);doc,b=read_glb(self.base(root))
   model={"geometries":[{"_positions":[[0,0,0],[1,0,0],[0,1,0]],"_normals":[[0,0,1]]*3,"_uvs":[[0,0],[1,0],[0,1]],"_face_indices":[0,1,2]}],"meshes":[{"geometry_index":0}]}
   added=append_model(doc,b,model,"TEST","uniform/shirt_in.model","a"*64,[.2,.3,.4,1])
   out=root/"out.glb";write_glb(doc,b,out);parsed,_=read_glb(out);prim=parsed["meshes"][0]["primitives"][0]
   self.assertEqual(added[0]["vertices"],3);self.assertIn("POSITION",prim["attributes"])
   self.assertNotIn("JOINTS_0",prim["attributes"]);self.assertNotIn("WEIGHTS_0",prim["attributes"])
   self.assertNotIn("skin",parsed["nodes"][1]);self.assertTrue(validate(out)["valid"])

 def test_remove_playersuit_shell_keeps_skeleton_and_remaps_remaining_meshes(self):
  doc={"nodes":[
      {"name":"ROOT","children":[1,2]},
      {"name":"playersuit_mesh_rest_pose_diagnostic","mesh":0,"skin":0},
      {"name":"FACE","mesh":1,"skin":1}],
       "meshes":[{"name":"playersuit"},{"name":"face"}],"skins":[{},{}]}
  report=remove_generic_playersuit_mesh(doc)
  self.assertEqual(report["removed_mesh_index"],0)
  self.assertNotIn("mesh",doc["nodes"][1])
  self.assertNotIn("skin",doc["nodes"][1])
  self.assertEqual(doc["nodes"][2]["mesh"],0)
  self.assertEqual(len(doc["meshes"]),1)
  self.assertEqual(len(doc["skins"]),2)

 def test_remove_playersuit_shell_rejects_missing_node(self):
  with self.assertRaisesRegex(ValueError,"exactly one"):
   remove_generic_playersuit_mesh({"nodes":[],"meshes":[]})


 def test_config_selected_short_sleeve_and_collar_candidate_sources_are_pinned(self):
  self.assertEqual(PARTS["sleeve_short_cap_001"][0], "dt35_x36.cpk")
  self.assertEqual(PARTS["sleeve_short_cap_001"][1],
      "common/character0/model/character/uniform/nocloth/sleeve_short_cap_001.model")
  self.assertEqual(PARTS["sleeve_short_cap_001"][2],
      "ca9b7381f26cf73cbd1a257445c3255328e0f766b9f40da7709aacb2d24ed301")
  self.assertEqual(PARTS["collar_001"][2],
      "8a650a73efeb249b51995df85dd49c0af79c44e675094bc6b293a83c7d491a94")

if __name__=="__main__":unittest.main(verbosity=2)
