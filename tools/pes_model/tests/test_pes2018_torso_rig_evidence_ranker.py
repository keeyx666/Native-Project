import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT=Path("tools/pes_model/pes2018_torso_rig_evidence_ranker.py")

class TorsoRigEvidenceRankerTests(unittest.TestCase):
    def test_active_torso_weights_rank_above_name_only_model(self):
        with tempfile.TemporaryDirectory() as td:
            root=Path(td)
            source={
                "models":[
                    {
                        "file":"torso.model","validated":True,"model_version":19,
                        "geometry_count":1,"mesh_count":1,"bone_name_count":4,
                        "bone_names":["sk_belly","sk_chest","sk_neck","sk_head"],
                        "meshes":[{"bone_group_names":["sk_belly","sk_chest","sk_neck","sk_head"]}],
                        "geometries":[{"active_bone_index_histograms":[
                            {"active_local_to_global_bone_counts":{"0:1:sk_belly":4,"1:2:sk_chest":5}}
                        ]}]
                    },
                    {
                        "file":"named_only.model","validated":True,"model_version":19,
                        "geometry_count":1,"mesh_count":1,"bone_name_count":1,
                        "bone_names":["sk_belly"],"meshes":[{"bone_group_names":[]}],
                        "geometries":[]
                    }
                ]
            }
            src=root/"probe.json";src.write_text(json.dumps(source))
            out=root/"rank.json"
            subprocess.run([sys.executable,str(SCRIPT),str(src),"--output",str(out)],check=True,capture_output=True,text=True)
            result=json.loads(out.read_text())
            self.assertEqual(result["models"][0]["file"],"torso.model")
            self.assertEqual(result["torso_candidates"],1)


    def test_broad_structural_probe_uses_mesh_groups_and_active_weight_names(self):
        # The nested dt36 batch probe does not emit a top-level bone_names list.
        with tempfile.TemporaryDirectory() as td:
            root=Path(td)
            source={
                "models":[{
                    "file":"generic_asset_0042.model","validated":True,"model_version":19,
                    "geometry_count":1,"mesh_count":1,"bone_name_count":0,
                    "meshes":[{
                        "bone_group_names":["sk_belly","sk_chest","sk_neck","sk_head","sk_pelvis"]
                    }],
                    "geometries":[{
                        "active_bone_index_histograms":[{
                            "active_local_to_global_bone_counts":{
                                "0:4:sk_belly":18,
                                "1:5:sk_chest":22,
                                "2:6:sk_neck":4
                            }
                        }]
                    }]
                }]
            }
            src=root/"nested-probe.json";src.write_text(json.dumps(source))
            out=root/"rank.json"
            subprocess.run([sys.executable,str(SCRIPT),str(src),"--output",str(out)],
                           check=True,capture_output=True,text=True)
            result=json.loads(out.read_text())
            model=result["models"][0]
            self.assertEqual(result["torso_candidates"],1)
            self.assertEqual(model["shared_face_body_chain_present"],
                             ["sk_belly","sk_chest","sk_neck","sk_head"])
            # The active histogram also contains sk_neck, but the ranker's
            # torso-weight subset intentionally includes only TORSO_BONES.
            # sk_pelvis is in the bone group but has no non-zero weight
            # in this fixture; only active weighted torso bones belong here.
            self.assertEqual(model["torso_bones_with_active_vertex_weights"],
                             ["sk_belly","sk_chest"])
            self.assertIn("sk_neck", model["shared_face_body_chain_present"])
            self.assertEqual(model["classification"],
                             "torso_candidate_requires_visual_and_bind_validation")

    def test_unvalidated_mesh_group_does_not_become_candidate(self):
        with tempfile.TemporaryDirectory() as td:
            root=Path(td)
            source={"models":[{
                "file":"unvalidated.model","validated":False,"model_version":19,
                "meshes":[{"bone_group_names":["sk_belly","sk_chest"]}],
                "geometries":[{"active_bone_index_histograms":[{
                    "active_local_to_global_bone_counts":{"0:1:sk_belly":1}
                }]}]
            }]}
            src=root/"probe.json";src.write_text(json.dumps(source))
            out=root/"rank.json"
            subprocess.run([sys.executable,str(SCRIPT),str(src),"--output",str(out)],
                           check=True,capture_output=True,text=True)
            result=json.loads(out.read_text())
            self.assertEqual(result["torso_candidates"],0)
            self.assertEqual(result["models"][0]["classification"],"not_proven_torso")

if __name__=="__main__":unittest.main()
