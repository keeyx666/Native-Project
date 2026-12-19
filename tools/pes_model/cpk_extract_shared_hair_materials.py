#!/usr/bin/env python3
"""Extract only named, uncompressed shared hair XML/MTL entries from a PES2018 CPK."""
from __future__ import annotations
import argparse, hashlib, json
from pathlib import Path

TARGETS = {
    "common/character1/model/character/face/common/hair_d.mtl",
    "common/character1/model/character/d/modD.mtl",
}
def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("cpk",type=Path)
    ap.add_argument("inventory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    inv=json.loads(a.inventory.read_text(encoding="utf-8"))
    header=inv.get("header_values") or {}
    content=header.get("ContentOffset")
    if not isinstance(content,int):
        raise SystemExit("Missing CpkHeader ContentOffset; refusing to guess offsets")
    rows=[e for e in inv.get("directory_entries",[]) if e.get("path","").lstrip("/") in TARGETS]
    found={e["path"].lstrip("/"):e for e in rows}
    missing=sorted(TARGETS-set(found))
    if missing: raise SystemExit("Target path(s) missing from TOC: "+", ".join(missing))
    a.output.mkdir(parents=True,exist_ok=True)
    manifest=[]
    with a.cpk.open("rb") as src:
        for path in sorted(TARGETS):
            e=found[path]; stored=e.get("file_size"); unpack=e.get("extract_size"); rel=e.get("file_offset")
            if not all(isinstance(x,int) for x in (stored,unpack,rel)) or stored<0 or rel<0:
                raise SystemExit(f"Invalid TOC size/offset for {path}")
            if stored != unpack:
                manifest.append({"path":path,"status":"skipped_compressed","stored_size":stored,"extract_size":unpack})
                continue
            candidates=[]
            for basis,off in (("file_offset",rel),("content_offset_plus_file_offset",content+rel)):
                if off<0 or off+stored>a.cpk.stat().st_size: continue
                src.seek(off); payload=src.read(stored)
                if len(payload)==stored and payload.lstrip().startswith(b"<"):
                    candidates.append((basis,off,payload))
            unique={(x[1],hashlib.sha256(x[2]).hexdigest()) for x in candidates}
            if len(unique)!=1:
                manifest.append({"path":path,"status":"ambiguous_offset","candidate_offsets":[{"basis":b,"offset":o} for b,o,_ in candidates]})
                continue
            basis,off,payload=candidates[0]
            out=a.output/Path(path).name
            out.write_bytes(payload)
            manifest.append({"path":path,"status":"extracted_xml_text","offset_basis":basis,"absolute_offset":off,
                "stored_size":stored,"sha256":hashlib.sha256(payload).hexdigest(),"output":str(out),
                "preview":payload[:512].decode("utf-8","replace")})
    (a.output/"manifest.json").write_text(json.dumps(manifest,indent=2),encoding="utf-8")
    print(json.dumps(manifest,indent=2))
if __name__=="__main__": main()
