#!/usr/bin/env python3
"""Probe FACE MODEL material sections in partial WESYS output without accepting incomplete models."""
from __future__ import annotations
import argparse, hashlib, json, struct, zlib
from pathlib import Path

def aligned_header(raw: bytes):
    pos=0
    while True:
        marker=raw.find(b"WESYS",pos)
        if marker<0: return None
        start=marker-3
        if start>=0 and start+16<=len(raw) and raw[start+4:start+8]==b"ESYS":
            return {"offset":start,"compressed":int.from_bytes(raw[start+8:start+12],"big"),
                    "decoded":int.from_bytes(raw[start+12:start+16],"big")}
        pos=marker+1

def partial_decode(raw: bytes):
    h=aligned_header(raw)
    if h is None: return b"",{"status":"no_aligned_wesys_header"}
    payload=raw[h["offset"]+16:]
    dec=zlib.decompressobj(); out=bytearray(); error=None
    for i in range(0,len(payload),4096):
        try: out.extend(dec.decompress(payload[i:i+4096]))
        except zlib.error as exc:
            error=str(exc); break
    if error is None:
        try: out.extend(dec.flush())
        except zlib.error as exc: error=str(exc)
    return bytes(out),{"status":"zlib_error" if error else ("complete" if dec.eof else "incomplete"),
                       "header_offset":h["offset"],"declared_compressed_bytes":h["compressed"],
                       "declared_decoded_bytes":h["decoded"],"actual_decoded_bytes":len(out),
                       "zlib_eof":dec.eof,"zlib_error":error}

def array_header(buf: bytes, base: int, expected_size: int):
    if base<0 or base+12>len(buf): raise ValueError("array_header_out_of_bounds")
    rel,count,size=struct.unpack_from(">III",buf,base)
    if rel<12 or size!=expected_size: raise ValueError("array_header_invalid")
    start=base+rel
    if count>2_000_000 or start+count*size>len(buf): raise ValueError("array_records_out_of_bounds")
    return {"base":base,"relative":rel,"count":count,"size":size,"start":start}

def probe_material_sections(data: bytes):
    result={"decoded_length":len(data)}
    if len(data)<24 or data[:8]!=b"MODEL\0\0\0":
        return {**result,"status":"partial_output_not_model"}
    toc_rel,_,version,_,_=struct.unpack_from(">IHHII",data,8)
    result["model_version"]=version
    if version!=19: return {**result,"status":"unsupported_model_version"}
    try:
        toc=array_header(data,8+toc_rel,4)
        if toc["count"]!=11: return {**result,"status":"unexpected_toc_count","toc_count":toc["count"]}
        result["toc_base"]=toc["base"]
        result["toc_start"]=toc["start"]
        sections={}
        for idx,expected in ((4,24),(6,4)):
            rel=struct.unpack_from(">I",data,toc["start"]+idx*4)[0]
            base=toc["base"]+rel
            try: sections[idx]=array_header(data,base,expected)
            except ValueError as exc:
                result[f"section{idx}_base"]=base
                result[f"section{idx}_status"]=str(exc)
                return {**result,"status":"material_sections_unavailable"}
        meshes=sections[4]; names=sections[6]
        material_names=[]
        for i in range(names["count"]):
            rel=struct.unpack_from(">I",data,names["start"]+i*4)[0]
            off=names["base"]+rel
            if off<0 or off>=len(data): raise ValueError("material_string_pointer_out_of_bounds")
            end=data.find(b"\0",off)
            if end<0: raise ValueError("material_string_unterminated")
            material_names.append(data[off:end].decode("utf-8","replace"))
        mesh_rows=[]
        for i in range(meshes["count"]):
            off=meshes["start"]+i*meshes["size"]
            rel=struct.unpack_from(">i",data,off+12)[0]
            target=meshes["base"]+rel
            delta=target-names["start"]
            slot=delta//4 if delta>=0 and delta%4==0 else None
            if slot is None or slot>=len(material_names):
                raise ValueError("mesh_material_pointer_outside_section6")
            name=material_names[slot]
            mesh_rows.append({"mesh_index":i,"section6_slot":slot,"material_name":name})
        result.update({"section4_count":meshes["count"],"section6_count":names["count"],
                       "material_names":material_names,"meshes":mesh_rows,
                       "status":"material_sections_recovered"})
        return result
    except (ValueError,struct.error) as exc:
        return {**result,"status":"material_sections_unavailable","error":str(exc)}

def inspect(path: Path, root: Path):
    raw=path.read_bytes()
    decoded,stream=partial_decode(raw)
    parsed=probe_material_sections(decoded)
    return {"path":str(path.relative_to(root)),"file_size":len(raw),
            "file_sha256":hashlib.sha256(raw).hexdigest(),
            "stream":stream,"material_probe":parsed,
            "fully_valid_model":stream.get("status")=="complete" and parsed.get("status")=="material_sections_recovered"}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[inspect(p,a.root) for p in sorted(a.root.rglob("face_high_x360.model"))]
    summary={"model_count":len(rows),
             "stream_status_counts":{k:sum(r["stream"].get("status")==k for r in rows) for k in sorted({r["stream"].get("status") for r in rows})},
             "material_probe_status_counts":{k:sum(r["material_probe"].get("status")==k for r in rows) for k in sorted({r["material_probe"].get("status") for r in rows})},
             "fully_valid_model_count":sum(r["fully_valid_model"] for r in rows),
             "partial_stream_material_sections_recovered":sum(r["stream"].get("status")!="complete" and r["material_probe"].get("status")=="material_sections_recovered" for r in rows)}
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"models":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
