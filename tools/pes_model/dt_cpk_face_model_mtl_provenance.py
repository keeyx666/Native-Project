#!/usr/bin/env python3
"""Read-only per-nested-DT-CPK face MODEL -> material pointer -> package-local MTL audit."""
from __future__ import annotations
import argparse, hashlib, json, re, struct, zlib
from pathlib import Path
import xml.etree.ElementTree as ET

def decode_wesys(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[4:8] != b"ESYS":
        return raw
    compressed = int.from_bytes(raw[8:12], "big")
    declared = int.from_bytes(raw[12:16], "big")
    payload = raw[16:]
    if compressed != len(payload):
        raise ValueError("WESYS compressed-size mismatch")
    dec=zlib.decompressobj(); out=dec.decompress(payload)+dec.flush()
    if not dec.eof or len(out)!=declared:
        raise ValueError("WESYS stream/declared-size mismatch")
    return out

def arr(buf, base, expected=None):
    if base<0 or base+12>len(buf): raise ValueError("array header out of bounds")
    rel,count,size=struct.unpack_from(">III",buf,base)
    if rel==0 and count==0: return {"base":base,"count":0,"size":size,"start":base+12}
    if rel<12 or (expected is not None and size!=expected): raise ValueError("array header invalid")
    start=base+rel
    if count>2_000_000 or start+count*size>len(buf): raise ValueError("array bounds invalid")
    return {"base":base,"count":count,"size":size,"start":start}

def cstr(buf, off):
    if off<0 or off>=len(buf): raise ValueError("string pointer out of bounds")
    end=buf.find(b"\0",off)
    if end<0: raise ValueError("unterminated string")
    return buf[off:end].decode("utf-8","replace")

def model_materials(path: Path):
    raw=path.read_bytes(); data=decode_wesys(raw)
    if len(data)<24 or data[:8]!=b"MODEL\0\0\0": raise ValueError("not decoded MODEL")
    toc_rel,_,version,_,_=struct.unpack_from(">IHHII",data,8)
    if version!=19: raise ValueError(f"unsupported MODEL version {version}")
    toc=arr(data,8+toc_rel,4)
    if toc["count"]!=11: raise ValueError(f"expected 11 sections, got {toc['count']}")
    sections=[]
    for i in range(11):
        rel=struct.unpack_from(">I",data,toc["start"]+i*4)[0]
        sections.append(arr(data,toc["base"]+rel,{4:24,5:4,6:4}.get(i)))
    meshes=sections[4]; names=sections[6]
    material_names=[]
    for i in range(names["count"]):
        rel=struct.unpack_from(">I",data,names["start"]+i*4)[0]
        material_names.append(cstr(data,names["base"]+rel))
    mesh_rows=[]
    for i in range(meshes["count"]):
        off=meshes["start"]+i*meshes["size"]
        rel=struct.unpack_from(">i",data,off+12)[0]
        target=meshes["base"]+rel
        delta=target-names["start"]
        slot=delta//4 if delta>=0 and delta%4==0 else None
        name=material_names[slot] if slot is not None and slot<len(material_names) else None
        mesh_rows.append({"mesh_index":i,"material_relative":rel,"material_pointer_target":target,
                          "section6_slot":slot,"material_name":name})
    return {"format_version":version,"model_sha256":hashlib.sha256(raw).hexdigest(),
            "mesh_count":meshes["count"],"section6_material_names":material_names,
            "meshes":mesh_rows}

def parse_mtl(path: Path):
    raw=path.read_bytes(); data=decode_wesys(raw)
    root=ET.fromstring(data.decode("utf-8-sig"))
    mats=[]
    for node in root.iter():
        if node.tag.rsplit("}",1)[-1].lower()!="material": continue
        attrs={k.rsplit("}",1)[-1]:v for k,v in node.attrib.items()}
        row={"name":attrs.get("name"),"shader":attrs.get("shader"),"samplers":[]}
        for sub in node.iter():
            if sub is node: continue
            if sub.tag.rsplit("}",1)[-1].lower()=="sampler":
                row["samplers"].append({k.rsplit("}",1)[-1]:v for k,v in sub.attrib.items()})
        mats.append(row)
    return {"path":str(path),"sha256":hashlib.sha256(raw).hexdigest(),"materials":mats}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path); ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    models=sorted(a.root.rglob("face_high_x360.model"))
    rows=[]
    for model in models:
        row={"model_path":str(model.relative_to(a.root))}
        try:
            parsed=model_materials(model); row.update(parsed); row["model_status"]="parsed"
            # Restrict face-model candidates to companion face MTLs in the same player folder.
            # Hair MTL is a separate asset family and can reuse names such as head_phong.
            package=model.parent
            mtl_paths=sorted(p for p in package.glob("*.mtl")
                             if p.name.lower() in {"face.mtl","facial.mtl"})
            mtls=[]
            for mtl in mtl_paths:
                try: mtls.append(parse_mtl(mtl))
                except Exception as exc: mtls.append({"path":str(mtl),"parse_error":repr(exc)})
            row["package_root"]=str(package.relative_to(a.root))
            row["package_mtl_count"]=len(mtl_paths)
            row["package_mtls"]=mtls
            definitions={}
            for m in mtls:
                for d in m.get("materials",[]):
                    definitions.setdefault(d.get("name"),[]).append({"mtl_path":m["path"],"shader":d.get("shader"),"samplers":d.get("samplers",[])})
            row["mesh_definition_candidates"]=[{"mesh_index":m["mesh_index"],"material_name":m["material_name"],
                "exact_package_mtl_definitions":definitions.get(m["material_name"],[])} for m in parsed["meshes"]]
        except Exception as exc:
            row["model_status"]="failed"; row["error"]=repr(exc)
        rows.append(row)
    summary={"model_count":len(rows),"parsed":sum(x.get("model_status")=="parsed" for x in rows),
             "failed":sum(x.get("model_status")!="parsed" for x in rows),
             "models_with_face_mtl":sum(any(Path(m.get("path","")).name.lower()=="face.mtl" for m in x.get("package_mtls",[])) for x in rows),
             "models_with_facial_mtl":sum(any(Path(m.get("path","")).name.lower()=="facial.mtl" for m in x.get("package_mtls",[])) for x in rows),
             "warning":"Package co-location is evidence of package membership, not proof of runtime selection. Only exact material-name definitions are reported; no basename/order fallback."}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"models":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
