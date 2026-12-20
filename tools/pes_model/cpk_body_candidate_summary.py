#!/usr/bin/env python3
"""Summarize raw extraction and MODEL structural evidence for likely torso candidates."""
from __future__ import annotations
import argparse, json
from pathlib import Path

TORSO_WORDS=("torso","chest","upperbody","lowerbody","fullbody","bodymesh","bodypart","trunk")

def load(path):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return None

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("extraction_root",type=Path)
    ap.add_argument("structural_report",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    structural=load(a.structural_report) or {}
    probes=[x for x in structural.get("models",[])]
    rows=[]
    for manifest_path in sorted(a.extraction_root.glob("*-extraction-manifest.json")):
        manifest=load(manifest_path) or {}
        for entry in manifest.get("entries",[]):
            path=str(entry.get("path",""))
            if not any(w in path.lower() for w in TORSO_WORDS):
                continue
            probe=next((x for x in probes if str(x.get("file","")).replace("\\\\","/").endswith("/"+path)),{})
            rows.append({
                "source_cpk":entry.get("source_cpk",manifest.get("source_cpk")),
                "path":path,
                "extraction_status":entry.get("status"),
                "stored_size":entry.get("stored_size"),
                "extract_size":entry.get("extract_size"),
                "decoded_probe_status":probe.get("status","not_decoded_or_not_model"),
                "model_version":probe.get("model_version"),
                "bone_count":probe.get("bone_count"),
                "geometry_count":probe.get("geometry_count"),
                "mesh_count":probe.get("mesh_count"),
                "reason":probe.get("reason")
            })
    rows.sort(key=lambda x:(x.get("decoded_probe_status")!="validated",x.get("source_cpk") or "",x["path"].lower()))
    summary={
        "candidate_count":len(rows),
        "raw_extracted":sum(x["extraction_status"]=="extracted_raw" for x in rows),
        "structurally_validated":sum(x["decoded_probe_status"]=="validated" for x in rows),
        "candidates":rows,
        "limitations":"Filename matching and structural MODEL checks only. A validated MODEL is not proof of torso anatomy, correct skeleton, skin weights, materials, seam fit, or production readiness."
    }
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps(summary,indent=2),encoding="utf-8")
    print(json.dumps({k:summary[k] for k in ("candidate_count","raw_extracted","structurally_validated")}))
if __name__=="__main__": main()
