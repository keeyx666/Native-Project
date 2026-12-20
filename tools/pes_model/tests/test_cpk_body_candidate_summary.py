import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path("tools/pes_model/cpk_body_candidate_summary.py")

class BodyCandidateSummaryTests(unittest.TestCase):
    def test_matches_full_extracted_path_not_only_basename(self):
        with tempfile.TemporaryDirectory() as td:
            root=Path(td)
            extraction=root/"extracted"
            extraction.mkdir()
            manifest={
                "source_cpk":"dt32_x36.cpk",
                "entries":[{
                    "source_cpk":"dt32_x36.cpk",
                    "path":"common/character/body/torso.model",
                    "status":"extracted_raw",
                    "stored_size":1024,
                    "extract_size":1024
                }]
            }
            (extraction/"dt32_x36-extraction-manifest.json").write_text(json.dumps(manifest))
            structural={
                "models":[{
                    "file":"dt32_x36/common/character/body/torso.model",
                    "status":"validated",
                    "model_version":19,
                    "bone_count":76,
                    "geometry_count":1,
                    "mesh_count":1
                }]
            }
            sr=root/"structural.json"
            sr.write_text(json.dumps(structural))
            out=root/"summary.json"
            subprocess.run([sys.executable,str(SCRIPT),str(extraction),str(sr),"--output",str(out)],check=True,capture_output=True,text=True)
            result=json.loads(out.read_text())
            self.assertEqual(result["structurally_validated"],1)
            self.assertEqual(result["candidates"][0]["mesh_count"],1)

if __name__=="__main__":
    unittest.main()
