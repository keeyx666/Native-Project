#!/usr/bin/env python3
"""Compare readable SKL name tokens with FMDL embedded bone names.

This is a name-correspondence audit only. It does not infer that SKL records
are transform records, establish a shared index order, or bind skeletons.
"""
from __future__ import annotations
import argparse, json, re, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
from fmdl_skin_material_preflight import parse_file

NAME_RE = re.compile(rb'(?<![A-Za-z0-9_])(?:sk|dsk|skf|skh)_[A-Za-z0-9_]+')

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('asset_root',type=Path)
    ap.add_argument('--output',type=Path,required=True)
    a=ap.parse_args(); root=a.asset_root.resolve()
    skl_rows=[]; skl_sets={}
    for p in sorted(root.rglob('*.skl')):
        tokens=list(dict.fromkeys(x.decode('ascii') for x in NAME_RE.findall(p.read_bytes())))
        rel=p.relative_to(root).as_posix(); skl_sets[rel]=set(tokens)
        skl_rows.append({'file':rel,'name_token_count':len(tokens),'tokens':tokens})
    fmdl_rows=[]; errors=[]
    for p in sorted(root.rglob('*.fmdl')):
        try:
            row=parse_file(p,root); names=set(row['bone_names'])
            comparisons=[]
            for sklf,sklnames in skl_sets.items():
                common=sorted(names & sklnames)
                comparisons.append({'skl_file':sklf,'fmdl_bone_name_count':len(names),'skl_name_count':len(sklnames),'exact_name_overlap_count':len(common),'overlap_sample':common[:20]})
            comparisons.sort(key=lambda x:(-x['exact_name_overlap_count'],x['skl_file']))
            fmdl_rows.append({'file':row['file'],'embedded_bone_count':row['bone_count'],'unique_embedded_bone_names':len(names),'best_name_overlap_candidates':comparisons[:3]})
        except Exception as e: errors.append({'file':p.relative_to(root).as_posix(),'error':str(e)})
    best=[]
    for fr in fmdl_rows:
        if fr['best_name_overlap_candidates']:
            c=fr['best_name_overlap_candidates'][0]
            best.append({'fmdl_file':fr['file'],'candidate_skl':c['skl_file'],'overlap':c['exact_name_overlap_count'],'fmdl_unique_names':fr['unique_embedded_bone_names'],'skl_names':c['skl_name_count']})
    report={'tool':'KeeyX Phase 150 SKL-FMDL name correspondence audit','scope':'exact string-name overlap only; no SKL record decoding, index-order proof, parent mapping, transform interpretation, or GLB skin generation','skl_total':len(skl_rows),'fmdl_total':len(list(root.rglob('*.fmdl'))),'fmdl_parsed':len(fmdl_rows),'fmdl_errors':errors,'skl_files':skl_rows,'fmdl_comparisons':fmdl_rows,'best_candidates':best,'gate':{'name_correspondence_observed':True,'external_skl_record_schema_verified':False,'skl_to_fmdl_bone_index_order_verified':False,'parent_hierarchy_equivalence_verified':False,'bind_pose_verified':False,'glb_skin_export_approved':False}}
    a.output.parent.mkdir(parents=True,exist_ok=True); a.output.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
    print(json.dumps({'skl_total':report['skl_total'],'fmdl_total':report['fmdl_total'],'fmdl_parsed':report['fmdl_parsed'],'fmdl_errors':len(errors),'top_candidates':best[:8]},indent=2))
if __name__=='__main__': main()
