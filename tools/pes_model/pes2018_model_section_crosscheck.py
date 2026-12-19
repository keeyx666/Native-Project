#!/usr/bin/env python3
"""Cross-model comparison of header-delimited candidate section ranges.

No section names or geometry semantics are assigned.
"""
from __future__ import annotations
import argparse,hashlib,json,struct
from pathlib import Path

def ranges(p:Path):
 b=p.read_bytes()
 if len(b)<64 or b[:5]!=b"MODEL": return None
 w=struct.unpack(">16I",b[:64]); offs=list(w[10:16])
 if offs!=sorted(offs) or any(x<64 or x>len(b) for x in offs): return None
 bounds=[0]+offs+[len(b)]
 out=[]
 for i,(s,e) in enumerate(zip(bounds,bounds[1:])):
  part=b[s:e]
  out.append({"ordinal":i,"start":s,"end":e,"length":len(part),
              "sha256":hashlib.sha256(part).hexdigest()})
 return out

def main():
 ap=argparse.ArgumentParser()
 ap.add_argument("directory",type=Path); ap.add_argument("--output",type=Path,required=True)
 a=ap.parse_args()
 rows=[]
 for p in sorted(a.directory.rglob("*.model")):
  rs=ranges(p)
  if rs is not None: rows.append({"file":p.name,"sections":rs})
 maxn=max((len(x["sections"]) for x in rows),default=0)
 summary=[]
 for ordinal in range(maxn):
  buckets={}
  for row in rows:
   if ordinal>=len(row["sections"]): continue
   s=row["sections"][ordinal]
   buckets.setdefault(s["sha256"],[]).append({"file":row["file"],"length":s["length"]})
  summary.append({"ordinal":ordinal,"hash_groups":[{"sha256":h,"members":m} for h,m in buckets.items()]})
 report={"models":rows,"cross_model_by_ordinal":summary,
         "interpretation_limit":"Ranges come from candidate header offsets. Identical hashes prove byte identity only, not section meaning."}
 a.output.parent.mkdir(parents=True,exist_ok=True)
 a.output.write_text(json.dumps(report,indent=2),encoding="utf-8")
 print(json.dumps({"models":len(rows),"ordinals":maxn}))
if __name__=="__main__":main()
