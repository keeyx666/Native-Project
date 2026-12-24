#!/usr/bin/env python3
"""Strictly validate and convert PES18 Basic_CNSR DXT source maps."""
from __future__ import annotations
import argparse, hashlib, json, math, struct, zlib
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any

BASE = "common/character1/model/character/parts/playersuit"
MTL_PATH = f"{BASE}/playersuit.mtl"
MAPS = {"DiffuseMap":"playersuit_bsm.dds","NormalMap":"playersuit_nrm.dds",
        "RoughnessMap":"playersuit_rgm.dds","SpecularMap":"playersuit_spe.dds"}
MAX_DDS = 32 * 1024 * 1024

class ConvertError(ValueError): pass

def sha(data: bytes) -> str: return hashlib.sha256(data).hexdigest()

def sampler_path(raw: str) -> str:
    v = raw.replace("\\", "/")
    if v.startswith("/") or ":" in v: raise ConvertError(f"unsafe MTL path: {raw!r}")
    parts = v.split("/")
    if parts[:1] == ["."]: parts = parts[1:]
    if not parts or any(x in ("", ".", "..") for x in parts):
        raise ConvertError(f"unsafe MTL path: {raw!r}")
    return "/".join(parts)

def parse_mtl(data: bytes) -> dict[str, Any]:
    try: root = ET.fromstring(data.decode("utf-8", "strict"))
    except (UnicodeDecodeError, ET.ParseError) as e: raise ConvertError(f"invalid MTL XML: {e}") from e
    if root.tag != "materialset": raise ConvertError(f"unexpected MTL root: {root.tag}")
    found = [m for m in root.findall("material") if m.get("shader") == "Basic_CNSR"]
    if len(found) != 1: raise ConvertError(f"expected exactly one Basic_CNSR material, found {len(found)}")
    mat = found[0]; samplers = {}
    for s in mat.findall("sampler"):
        n,p = s.get("name"),s.get("path")
        if not n or not p or n in samplers: raise ConvertError(f"invalid/duplicate sampler {n!r}")
        samplers[n] = {**s.attrib,"path":sampler_path(p)}
    if set(samplers) != set(MAPS): raise ConvertError(f"unexpected sampler roles: {sorted(samplers)}")
    for role,filename in MAPS.items():
        if samplers[role]["path"] != filename: raise ConvertError(f"{role} path must be local {filename}")
        srgb = "1" if role == "DiffuseMap" else "0"
        actual_srgb = samplers[role].get("srgb")
        if role == "RoughnessMap" and actual_srgb is None:
            # PES18 source MTL omits this attribute for RoughnessMap; preserve omission.
            continue
        if actual_srgb != srgb:
            raise ConvertError(f"{role} expected sRGB={srgb}, got {actual_srgb!r}")
    states = {}
    for s in mat.findall("state"):
        n,v=s.get("name"),s.get("value")
        if not n or v is None or n in states: raise ConvertError("invalid/duplicate material state")
        states[n]=v
    return {"name":mat.get("name",""),"shader":"Basic_CNSR","samplers":samplers,
            "states":states,"xml_sha256":sha(data)}

def rgb565(v: int):
    r,g,b=(v>>11)&31,(v>>5)&63,v&31
    return ((r*255+15)//31,(g*255+31)//63,(b*255+15)//31)

def color_block(b: bytes, force4=False):
    if len(b)!=8: raise ConvertError("truncated DXT color block")
    c0,c1,bits=struct.unpack("<HHI",b); p0,p1=rgb565(c0),rgb565(c1)
    pal=[(*p0,255),(*p1,255)]
    if c0>c1 or force4:
        pal += [tuple((2*p0[i]+p1[i])//3 for i in range(3))+(255,),
                tuple((p0[i]+2*p1[i])//3 for i in range(3))+(255,)]
    else: pal += [tuple((p0[i]+p1[i])//2 for i in range(3))+(255,),(0,0,0,0)]
    return [pal[(bits>>(2*i))&3] for i in range(16)]

def decode_dxt1(b: bytes): return color_block(b)

def decode_dxt5(b: bytes):
    if len(b)!=16: raise ConvertError("truncated DXT5 block")
    a0,a1=b[0],b[1]; bits=int.from_bytes(b[2:8],"little")
    if a0>a1: alpha=[a0,a1]+[((7-i)*a0+i*a1)//7 for i in range(1,7)]
    else: alpha=[a0,a1]+[((5-i)*a0+i*a1)//5 for i in range(1,5)]+[0,255]
    colors=color_block(b[8:16],True)
    return [(c[0],c[1],c[2],alpha[(bits>>(3*i))&7]) for i,c in enumerate(colors)]

def png_chunk(kind: bytes, data: bytes):
    return struct.pack(">I",len(data))+kind+data+struct.pack(">I",zlib.crc32(kind+data)&0xffffffff)

def encode_png(w: int,h: int,rgba: bytes):
    if len(rgba)!=w*h*4: raise ConvertError("RGBA length mismatch")
    stride=w*4; scan=b"".join(b"\x00"+rgba[y*stride:(y+1)*stride] for y in range(h))
    return b"\x89PNG\r\n\x1a\n"+png_chunk(b"IHDR",struct.pack(">2I5B",w,h,8,6,0,0,0))+png_chunk(b"IDAT",zlib.compress(scan,9))+png_chunk(b"IEND",b"")

def verify_png(data: bytes):
    if not data.startswith(b"\x89PNG\r\n\x1a\n"): raise ConvertError("PNG signature missing")
    pos=8; dims=None; idat=bytearray(); ended=False
    while pos<len(data):
        if pos+12>len(data): raise ConvertError("truncated PNG")
        n=struct.unpack_from(">I",data,pos)[0]; kind=data[pos+4:pos+8]; a=pos+8; z=a+n
        if z+4>len(data): raise ConvertError("PNG chunk bounds")
        payload=data[a:z]; crc=struct.unpack_from(">I",data,z)[0]
        if zlib.crc32(kind+payload)&0xffffffff != crc: raise ConvertError("PNG CRC")
        if kind==b"IHDR":
            if n!=13: raise ConvertError("PNG IHDR size")
            dims=list(struct.unpack_from(">II",payload,0))
        elif kind==b"IDAT": idat.extend(payload)
        elif kind==b"IEND":
            if n or z+4!=len(data): raise ConvertError("PNG IEND")
            ended=True; break
        pos=z+4
    if dims is None or not ended: raise ConvertError("PNG incomplete")
    raw=zlib.decompress(bytes(idat))
    if len(raw)!=dims[1]*(1+dims[0]*4): raise ConvertError("PNG scanline size")
    return {"valid":True,"dimensions":dims,"rgba8_scanline_bytes":len(raw)}

def parse_dds(data: bytes):
    if len(data)<128 or data[:4]!=b"DDS ": raise ConvertError("invalid DDS header")
    if len(data)>MAX_DDS: raise ConvertError("DDS size limit exceeded")
    hs,flags,h,w,pitch,depth,mips=struct.unpack_from("<7I",data,4)
    pfs,pff=struct.unpack_from("<2I",data,76)
    try: fourcc=data[84:88].decode("ascii","strict")
    except UnicodeDecodeError as e: raise ConvertError("invalid DDS FourCC") from e
    if hs!=124 or pfs!=32 or not w or not h: raise ConvertError("bad DDS header fields")
    if fourcc not in ("DXT1","DXT5"): raise ConvertError(f"unsupported DDS format {fourcc!r}")
    mips=max(1,mips); block=8 if fourcc=="DXT1" else 16
    sizes=[]; mw,mh=w,h
    for _ in range(mips):
        sizes.append(max(1,(mw+3)//4)*max(1,(mh+3)//4)*block)
        mw,mh=max(1,mw//2),max(1,mh//2)
    if sum(sizes)!=len(data)-128: raise ConvertError(f"mip sizes expect {sum(sizes)}, got {len(data)-128}")
    bx,by=(w+3)//4,(h+3)//4; stride=8 if fourcc=="DXT1" else 16
    decoder=decode_dxt1 if fourcc=="DXT1" else decode_dxt5
    rgba=bytearray(w*h*4); top=data[128:128+sizes[0]]
    for yb in range(by):
        for xb in range(bx):
            pxs=decoder(top[(yb*bx+xb)*stride:(yb*bx+xb+1)*stride])
            for py in range(4):
                for px in range(4):
                    x,y=xb*4+px,yb*4+py
                    if x<w and y<h:
                        o=(y*w+x)*4; rgba[o:o+4]=bytes(pxs[py*4+px])
    info={"width":w,"height":h,"fourcc":fourcc,"mip_count":mips,
          "dds_bytes":len(data),"dds_sha256":sha(data),"mip_payload_exact":True,
          "top_mip_payload_bytes":sizes[0],"full_mip_payload_bytes":sum(sizes)}
    return info,encode_png(w,h,bytes(rgba))

def convert(cpk: Path, inventory_path: Path, out: Path):
    from pes18_playersuit_skin_glb_export import read_entry_payload
    inv=json.loads(inventory_path.read_text(encoding="utf-8"))
    header,entries=inv.get("header_values"),inv.get("directory_entries")
    if not isinstance(header,dict) or not isinstance(entries,list): raise ConvertError("invalid CPK inventory")
    if inv.get("size_bytes") not in (None,cpk.stat().st_size): raise ConvertError("CPK source size mismatch")
    mtl,mtl_src,_=read_entry_payload(cpk,header,entries,MTL_PATH)
    material=parse_mtl(mtl); out.mkdir(parents=True,exist_ok=True)
    (out/"playersuit.mtl.xml").write_bytes(mtl)
    dds_dir,png_dir=out/"source-dds",out/"preview-png"; dds_dir.mkdir(exist_ok=True); png_dir.mkdir(exist_ok=True)
    result={}
    for role,filename in MAPS.items():
        path=f"{BASE}/{filename}"; raw,src,_=read_entry_payload(cpk,header,entries,path)
        info,png=parse_dds(raw); png_check=verify_png(png)
        (dds_dir/filename).write_bytes(raw); png_name=filename[:-4]+".png"; (png_dir/png_name).write_bytes(png)
        result[role]={"path":path,"sampler":material["samplers"][role],"source":src,"dds":info,
                      "png":{**png_check,"path":f"preview-png/{png_name}","bytes":len(png),"sha256":sha(png)}}
    report={"format":"keeyx-pes18-basic-cnsr-conversion-v1",
        "status":"source_mtl_and_all_dds_mips_validated_top_mips_converted",
        "source_cpk":cpk.name,"source_cpk_sha256":inv.get("sha256"),
        "material_source":mtl_src,"material":material,"maps":result,
        "conversion":{"dds":"DXT1/DXT5 top mip -> RGBA8 PNG; full DDS retained",
          "pbr":"no guessed shader-equivalent mapping; sampler roles and sRGB flags preserved"},
        "limitations":["PNG files are top-mip previews; source DDS preserves all mips.",
          "SpecularMap/RoughnessMap are not reinterpreted as glTF metallic-roughness channels.",
          "No production player GLB, Android asset, player registry, or roster entry is created."]}
    (out/"material-conversion-report.json").write_text(json.dumps(report,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
    return report

def main():
    p=argparse.ArgumentParser(); p.add_argument("cpk",type=Path); p.add_argument("inventory",type=Path)
    p.add_argument("--output",type=Path,required=True); a=p.parse_args()
    r=convert(a.cpk,a.inventory,a.output)
    print(json.dumps({"status":r["status"],"shader":r["material"]["shader"],
      "maps":{k:{"format":v["dds"]["fourcc"],"dimensions":v["png"]["dimensions"],
      "mips":v["dds"]["mip_count"]} for k,v in r["maps"].items()}},indent=2))
if __name__=="__main__": main()
