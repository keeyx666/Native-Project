#!/usr/bin/env python3
"""Read-only CRI UTF table and CPK directory inventory."""
from __future__ import annotations
import argparse, hashlib, json, struct
from pathlib import Path

MAGIC = b"@UTF"
SIZES = {0:1, 1:1, 2:2, 3:2, 4:4, 5:4, 6:8, 7:8, 8:4, 10:4, 11:8}

def cstring(buf, pos, limit):
    if pos < 0 or pos >= min(limit, len(buf)): return ""
    end=buf.find(b"\0",pos,min(limit,len(buf)))
    if end<0: end=min(limit,len(buf))
    return buf[pos:end].decode("utf-8","replace")

def value_at(buf,p,typ,strings,data,end):
    if typ in (0,1): return buf[p]
    if typ in (2,3): return struct.unpack_from(">H",buf,p)[0]
    if typ in (4,5): return struct.unpack_from(">I",buf,p)[0]
    if typ in (6,7): return struct.unpack_from(">Q",buf,p)[0]
    if typ==8: return struct.unpack_from(">f",buf,p)[0]
    if typ==10: return cstring(buf,strings+struct.unpack_from(">I",buf,p)[0],end)
    if typ==11:
        rel,size=struct.unpack_from(">II",buf,p)
        return {"data_offset":data+rel,"data_size":size}
    raise ValueError("unknown UTF type")

def parse_utf(buf,start):
    if buf[start:start+4]!=MAGIC or start+32>len(buf): return None
    size,rr,sr,dr=struct.unpack_from(">IIII",buf,start+4)
    end=start+8+size
    if size<24 or end>len(buf): return None
    base=start+8; rows_off,strings_off,data_off=base+rr,base+sr,base+dr
    name_rel,ncols,rowlen,nrows=struct.unpack_from(">IHHI",buf,start+20)
    if not (0<ncols<=512 and nrows<=2_000_000 and 0<rowlen<=65535): return None
    cols=[]; cp=start+32
    try:
        for _ in range(ncols):
            flags=buf[cp]
            name_rel_col=struct.unpack_from(">I",buf,cp+1)[0]
            cp+=5
            name=cstring(buf,strings_off+name_rel_col,end)
            storage,typ=flags&0xF0,flags&0x0F
            const=None
            if storage==0x30:
                if typ not in SIZES or cp+SIZES[typ]>end: return None
                if typ==11:
                    rel,sz=struct.unpack_from(">II",buf,cp)
                    const={"data_offset":data_off+rel,"data_size":sz}
                else:
                    const=value_at(buf,cp,typ,strings_off,data_off,end)
                cp+=SIZES[typ]
            cols.append((name,flags,const))
        if rows_off<cp or rows_off+nrows*rowlen>end or strings_off>=end: return None
        rows=[]
        for ri in range(nrows):
            p=rows_off+ri*rowlen; row={}
            for name,flags,const in cols:
                storage,typ=flags&0xF0,flags&0x0F
                if storage==0x00: continue
                if storage==0x10: row[name]=0; continue
                if storage==0x30: row[name]=const; continue
                if storage!=0x50 or typ not in SIZES: return None
                n=SIZES[typ]
                if p+n>rows_off+(ri+1)*rowlen: return None
                if typ==11:
                    rel,sz=struct.unpack_from(">II",buf,p)
                    row[name]={"data_offset":data_off+rel,"data_size":sz}
                else:
                    row[name]=value_at(buf,p,typ,strings_off,data_off,end)
                p+=n
            rows.append(row)
        return {"table_name":cstring(buf,strings_off+name_rel,end),"offset":start,
                "table_size":size,"columns":[{"name":n,"flags":f,"constant":v} for n,f,v in cols],"rows":rows}
    except (IndexError,struct.error,ValueError):
        return None

def decrypt_utf(packet):
    out=bytearray(len(packet)); key=0x655F; mul=0x4115
    for i,b in enumerate(packet):
        out[i]=b^(key&0xFF)
        key=(key*mul)&0xFFFFFFFF
    return bytes(out)

def read_packet(buf, offset, tag):
    if offset<0 or offset+16>len(buf) or buf[offset:offset+4]!=tag:
        return None
    # CRI packet header: tag, reserved uint32 LE, payload length uint64 LE
    length=struct.unpack_from("<Q",buf,offset+8)[0]
    start=offset+16
    if length<=0 or start+length>len(buf): return None
    packet=buf[start:start+length]
    if packet[:4]!=MAGIC:
        packet=decrypt_utf(packet)
    if packet[:4]!=MAGIC: return None
    return packet

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("cpk",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    ap.add_argument("--scan-mb",type=int,default=64)
    a=ap.parse_args()
    sha=hashlib.sha256()
    with a.cpk.open("rb") as f:
        while True:
            b=f.read(4*1024*1024)
            if not b: break
            sha.update(b)
    limit=min(a.cpk.stat().st_size,a.scan_mb*1024*1024)
    with a.cpk.open("rb") as f: data=f.read(limit)
    tables=[]; packets=[]
    cpk_packet=read_packet(data,0,b"CPK ")
    if cpk_packet:
        t=parse_utf(cpk_packet,0)
        if t:
            tables.append(t)
            packets.append({"kind":"CPK_HDR","table_name":t["table_name"]})
            header=t["rows"][0] if t["rows"] else {}
            for key,tag,label in (("TocOffset",b"TOC ","TOC_HDR"),
                                  ("EtocOffset",b"ETOC","ETOC_HDR"),
                                  ("ItocOffset",b"ITOC","ITOC_HDR"),
                                  ("GtocOffset",b"GTOC","GTOC_HDR")):
                off=header.get(key)
                if isinstance(off,int) and off not in (0xFFFFFFFFFFFFFFFF,0xFFFFFFFF):
                    packet=read_packet(data,off,tag)
                    if packet:
                        sub=parse_utf(packet,0)
                        if sub:
                            tables.append(sub)
                            packets.append({"kind":label,"offset":off,"table_name":sub["table_name"]})
    else:
        pos=0
        while True:
            pos=data.find(MAGIC,pos)
            if pos<0: break
            t=parse_utf(data,pos)
            if t: tables.append(t)
            pos+=4
    entries=[]
    for t in tables:
        if "toc" not in t["table_name"].lower(): continue
        for r in t["rows"]:
            fn=r.get("FileName","")
            dn=r.get("DirName","")
            if fn or dn:
                entries.append({"table":t["table_name"],
                    "path":(str(dn).strip("/")+"/" if dn else "")+str(fn),
                    "file_size":r.get("FileSize"),"extract_size":r.get("ExtractSize"),
                    "file_offset":r.get("FileOffset"),"id":r.get("ID")})
    report={"file":a.cpk.name,"size_bytes":a.cpk.stat().st_size,"sha256":sha.hexdigest(),
        "scan_prefix_bytes":limit,\n        "header_values":(tables[0]["rows"][0] if tables and tables[0]["table_name"]=="CpkHeader" else {}),
        "packets":packets,"tables":[{"name":t["table_name"],"offset":t["offset"],"row_count":len(t["rows"]),
                   "columns":[c["name"] for c in t["columns"]]} for t in tables],
        "directory_entry_count":len(entries),"directory_entries":entries,
        "limitations":"Read-only CRI UTF parser. Scans only the configured prefix; does not decompress or extract files. Encrypted or later directory tables may require additional handling."}
    a.output.write_text(json.dumps(report,indent=2),encoding="utf-8")
    print(json.dumps({"file":report["file"],"tables":len(tables),
        "directory_entries":len(entries),"output":str(a.output)}))
if __name__=="__main__": main()
