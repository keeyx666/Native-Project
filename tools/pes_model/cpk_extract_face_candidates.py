#!/usr/bin/env python3
"""Extract selected body/face CPK entries, including referenced skin texture candidates."""
import argparse, json
from pathlib import Path

TARGETS={
 "common/character1/model/character/body/body.skl",
 "common/character1/model/character/body/arm.model",
 "common/character1/model/character/body/arm_cap.model",
 "common/character1/model/character/body/arm_half.model",
 "common/character1/model/character/body/body.mtl",
 "common/character1/model/character/body/skin_bsm_1.dds",
 "common/character1/model/character/body/skin_bsm_2.dds",
 "common/character1/model/character/body/skin_bsm_3.dds",
 "common/character1/model/character/body/skin_bsm_4.dds",
 "common/character1/model/character/body/skin_bsm_5.dds",
 "common/character1/model/character/body/skin_bsm_6.dds",
 "common/character1/model/character/body/skin_normal_detail.dds",
 "common/character1/model/character/body/skin_nrm.dds",
 "common/character1/model/character/body/skin_specular_roughness.dds",
 "common/character1/model/character/body/skin_sweat_mask.dds",
 "common/character1/model/character/body/sweat_reflection.dds",
 "common/character1/model/character/body/thigh_long.model",
 "common/character1/model/character/body/thigh_middle.model",
 "common/character1/model/character/body/thigh_short.model",
 "common/character1/model/character/face/montage/facebonepoint.bin",
 "common/character1/model/character/face/montage/facial.model",
 "common/character1/model/character/face/montage/facial2d.model",
}

def main():
 ap=argparse.ArgumentParser()
 ap.add_argument("cpk",type=Path); ap.add_argument("report",type=Path)
 ap.add_argument("--output",type=Path,required=True)
 a=ap.parse_args()
 d=json.loads(a.report.read_text(encoding="utf-8"))
 hdr=next((x for x in d["tables"] if x["name"]=="CpkHeader"),None)
 if not hdr: raise SystemExit("CpkHeader not found")
 # Header row values are included in parser output only in detailed table data;
 # use explicit values exported by parser in the next revision.
 header=d.get("header_values")
 if not header: raise SystemExit("header_values missing; refusing to guess content base")
 content=int(header["ContentOffset"]); toc=int(header["TocOffset"])
 base=min(content,toc)
 a.output.mkdir(parents=True,exist_ok=True)
 done=[]
 with a.cpk.open("rb") as src:
  for e in d["directory_entries"]:
   path=e["path"].lstrip("/")
   if path not in TARGETS: continue
   size=int(e["file_size"]); unpack=int(e["extract_size"])
   if size!=unpack: 
    done.append({"path":path,"status":"skipped_compressed","stored":size,"extract":unpack}); continue
   off=base+int(e["file_offset"])
   src.seek(off); b=src.read(size)
   if len(b)!=size: raise SystemExit(f"short read for {path}")
   out=a.output/path
   out.parent.mkdir(parents=True,exist_ok=True); out.write_bytes(b)
   done.append({"path":path,"status":"extracted_raw","offset":off,"size":size})
 (a.output/"extraction_manifest.json").write_text(json.dumps(done,indent=2),encoding="utf-8")
 print(json.dumps(done))
if __name__=="__main__": main()
