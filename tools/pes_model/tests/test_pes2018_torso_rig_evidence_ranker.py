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

if __name__=="__main__":unittest.main()
