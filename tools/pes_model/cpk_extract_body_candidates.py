#!/usr/bin/env python3
"""Extract only raw, path-matched body model candidates using parsed CPK offsets."""
from __future__ import annotations
import argparse, hashlib, json
from pathlib import Path

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("cpk",type=Path)
    ap.add_argument("report",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    ap.add_argument("--max-size-mb",type=int,default=128)
    a=ap.parse_args()
    report=json.loads(a.report.read_text(encoding="utf-8"))
    header=report.get("header_values") or {}
    if not isinstance(header.get("ContentOffset"),int) or not isinstance(header.get("TocOffset"),int):
        raise SystemExit("Missing validated integer CPK offsets; refusing extraction")
    base=min(header["ContentOffset"],header["TocOffset"])
    candidates=json.loads((a.report.parent/("body-candidates-"+a.cpk.name.replace(".cpk",".json").split("/")[-1])).read_text()) if False else None
    rows=[]
    limit=a.max_size_mb*1024*1024
    a.output.mkdir(parents=True,exist_ok=True)
    with a.cpk.open("rb") as src:
        for e in report.get("directory_entries",[]):
            path=str(e.get("path","")).replace("\\","/").lstrip("/")
            low=path.lower()
            if not any(k in low for k in ("body","torso","chest","neck","shoulder","arm","hand","thigh","leg","skin","muscle","upper","lower","trunk")):
                continue
            if Path(path).suffix.lower() not in (".model",".fmdl",".skl",".mtl",".dds",".ftex",".bin"):
                continue
            stored=e.get("file_size"); unpack=e.get("extract_size"); rel=e.get("file_offset")
            row={"source_cpk":a.cpk.name,"path":path,"stored_size":stored,"extract_size":unpack,"relative_offset":rel}
            if not all(isinstance(v,int) and v>=0 for v in (stored,unpack,rel)):
                row["status"]="invalid_directory_metadata"; rows.append(row); continue
            if stored!=unpack:
                row["status"]="compressed_not_extracted"; rows.append(row); continue
            if stored>limit:
                row["status"]="over_size_limit"; rows.append(row); continue
            off=base+rel
            if off+stored>a.cpk.stat().st_size:
                row["status"]="out_of_bounds"; rows.append(row); continue
            src.seek(off); data=src.read(stored)
            if len(data)!=stored:
                row["status"]="short_read"; rows.append(row); continue
            dest=a.output/a.cpk.stem/path
            dest.parent.mkdir(parents=True,exist_ok=True); dest.write_bytes(data)
            row.update({"status":"extracted_raw","absolute_offset":off,"sha256":hashlib.sha256(data).hexdigest(),"output":str(dest)})
            rows.append(row)
    out={"source_cpk":a.cpk.name,"content_base":base,"candidate_count":len(rows),"extracted_count":sum(x["status"]=="extracted_raw" for x in rows),"entries":rows,
         "limitations":"Path match is heuristic. Extraction preserves raw bytes only; compressed entries are skipped and geometry semantics are not asserted."}
    (a.output/(a.cpk.stem+"-extraction-manifest.json")).write_text(json.dumps(out,indent=2),encoding="utf-8")
    print(json.dumps({"cpk":a.cpk.name,"candidates":len(rows),"extracted":out["extracted_count"]}))
if __name__=="__main__": main()
