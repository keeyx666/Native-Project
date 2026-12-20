#!/usr/bin/env python3
"""Build per-player FACE texture readiness from extracted files and DDS validation output."""
from __future__ import annotations
import argparse, json
from collections import Counter
from pathlib import Path

ASSETS=("face.dds","face_normal.dds","face_specular_roughness.dds","eye_occlusion.dds",
        "hair_col.dds","hair_spe.dds","hair_parts_col.dds","hair_parts_spe.dds")
CORE=("face.dds","face_normal.dds","face_specular_roughness.dds","eye_occlusion.dds")

def classify(report_row):
    if report_row is None:
        return "no_aligned_wesys_header"
    segments=report_row.get("segments",[])
    if any(s.get("dds_header_status")=="valid_dxt_mip_payload" for s in segments):
        return "valid_dds"
    if any(s.get("segment_status")=="incomplete_stream" for s in segments):
        return "incomplete_stream"
    if any(s.get("segment_status")=="zlib_error" for s in segments):
        return "zlib_error"
    if any(s.get("segment_status")=="strict_complete" for s in segments):
        return "complete_non_dds_segment"
    return "unresolved"

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--extracted-root",type=Path,required=True)
    ap.add_argument("--dds-report",type=Path,required=True)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    validation=json.loads(a.dds_report.read_text(encoding="utf-8"))
    by_path={r["path"]:r for r in validation.get("files",[])}
    players={}
    for name in ASSETS:
        for path in a.extracted_root.rglob(name):
            rel=str(path.relative_to(a.extracted_root))
            parts=Path(rel).parts
            if len(parts)<2: continue
            player_id=parts[-2]
            item=players.setdefault(player_id,{})
            item[name]={"present":True,"status":classify(by_path.get(rel))}
    for player_id,item in players.items():
        for name in ASSETS:
            item.setdefault(name,{"present":False,"status":"not_present"})
        item["core_face_texture_set_ready"]=all(item[n]["status"]=="valid_dds" for n in CORE)
        item["hair_base_texture_pair_ready"]=all(item[n]["status"]=="valid_dds" for n in ("hair_col.dds","hair_spe.dds"))
        item["hair_parts_texture_pair_ready"]=all(item[n]["status"]=="valid_dds" for n in ("hair_parts_col.dds","hair_parts_spe.dds"))
    asset_counts={}
    for name in ASSETS:
        asset_counts[name]=dict(Counter(p[name]["status"] for p in players.values()))
    summary={"player_count":len(players),
             "asset_status_counts":asset_counts,
             "core_face_texture_set_ready_players":sum(p["core_face_texture_set_ready"] for p in players.values()),
             "hair_base_texture_pair_ready_players":sum(p["hair_base_texture_pair_ready"] for p in players.values()),
             "hair_parts_texture_pair_ready_players":sum(p["hair_parts_texture_pair_ready"] for p in players.values())}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"players":players},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
