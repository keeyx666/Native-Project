#!/usr/bin/env python3
"""Read CRI UTF tables in a PES 2018 CPK and export TOC metadata."""
import argparse, json, struct, csv, sys
from pathlib import Path

TYPES = {0:"u8",1:"s8",2:"u16",3:"s16",4:"u32",5:"s32",6:"u64",7:"s64",8:"f32",9:"f64",10:"string",11:"data"}
SIZES = {0:1,1:1,2:2,3:2,4:4,5:4,6:8,7:8,8:4,9:8,10:4,11:8}

class Reader:
    def __init__(self, data): self.d=data
    def u16(self,p): return struct.unpack_from(">H",self.d,p)[0]
    def u32(self,p): return struct.unpack_from(">I",self.d,p)[0]
    def read_utf(self, base):
        d=self.d
        if d[base:base+4] == bytes((x ^ 0xFF) for x in b"@UTF"):
            # CRI CPK metadata may store UTF tables XOR-masked with 0xFF.
            size_bytes=bytes(x ^ 0xFF for x in d[base+4:base+8])
            if len(size_bytes)!=4: raise ValueError("truncated masked UTF header")
            table_size=struct.unpack(">I",size_bytes)[0]
            total=8+table_size
            if base+total>len(d): raise ValueError("masked UTF table exceeds file bounds")
            decoded=bytes(x ^ 0xFF for x in d[base:base+total])
            parsed=Reader(decoded).read_utf(0)
            parsed["base"]=base
            parsed["masked_xor_ff"]=True
            return parsed
        if d[base:base+4] != b"@UTF": raise ValueError(f"UTF signature missing at 0x{base:X}")
        table_size=self.u32(base+4)
        rows_off=self.u32(base+8); strings_off=self.u32(base+12); data_off=self.u32(base+16)
        name_off=self.u32(base+20); cols=self.u16(base+24); row_width=self.u16(base+26); row_count=self.u32(base+28)
        end=base+8+table_size
        def string(off):
            p=base+strings_off+off
            q=d.find(b"\0",p,end)
            if q<0: raise ValueError("unterminated UTF string")
            return d[p:q].decode("utf-8","replace")
        table_name=string(name_off)
        p=base+32
        columns=[]
        for _ in range(cols):
            desc=d[p]; p+=1
            storage=desc&0xF0; typ=desc&0x1f
            name=string(self.u16(p)); p+=2
            const=None
            if storage==0x60: # constant
                const,p=self.value(typ,p,base,data_off,end)
            columns.append({"name":name,"storage":storage,"type":typ,"constant":const})
        rows=[]
        row_start=base+rows_off
        for ri in range(row_count):
            rp=row_start+ri*row_width
            row={}
            for c in columns:
                st,ty=c["storage"],c["type"]
                if st==0x10: val=None
                elif st==0x30: val=c["constant"]
                elif st==0x50:
                    val,rp=self.value(ty,rp,base,data_off,end)
                else: raise ValueError(f"unknown storage 0x{st:X} for {c['name']}")
                row[c["name"]]=val
            rows.append(row)
        return {"table":table_name,"base":base,"table_size":table_size,"rows":rows,"columns":[{"name":c["name"],"type":TYPES.get(c["type"],str(c["type"])),"storage":c["storage"]} for c in columns]}
    def value(self, typ, p, base, data_off, end):
        d=self.d
        if typ==0: return d[p],p+1
        if typ==1: return struct.unpack_from(">b",d,p)[0],p+1
        if typ==2: return struct.unpack_from(">H",d,p)[0],p+2
        if typ==3: return struct.unpack_from(">h",d,p)[0],p+2
        if typ==4: return struct.unpack_from(">I",d,p)[0],p+4
        if typ==5: return struct.unpack_from(">i",d,p)[0],p+4
        if typ==6: return struct.unpack_from(">Q",d,p)[0],p+8
        if typ==7: return struct.unpack_from(">q",d,p)[0],p+8
        if typ==8: return struct.unpack_from(">f",d,p)[0],p+4
        if typ==9: return struct.unpack_from(">d",d,p)[0],p+8
        if typ==10:
            off=struct.unpack_from(">I",d,p)[0]
            # String offsets are relative to UTF string area; resolve via table header.
            str_area=base+self.u32(base+12)
            q=str_area+off; z=d.find(b"\0",q,end)
            if z<0: raise ValueError("unterminated row string")
            return d[q:z].decode("utf-8","replace"),p+4
        if typ==11:
            off,size=struct.unpack_from(">II",d,p)
            return {"offset":off,"size":size},p+8
        raise ValueError(f"unsupported UTF type {typ}")

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("cpk")
    ap.add_argument("--out",default="cpk-map")
    a=ap.parse_args()
    path=Path(a.cpk); data=path.read_bytes(); r=Reader(data)
    if data[:4]!=b"CPK ":
        raise SystemExit("File does not begin with CPK signature")
    # CPK header placement varies between files/builds. Scan a bounded prefix
    # for candidate UTF signatures and accept the first structurally valid table.
    header=None; header_offset=None; parse_errors=[]
    scan_limit=min(len(data), 1024*1024)
    pos=0
    while True:
        plain=data.find(b"@UTF",pos,scan_limit)
        masked=data.find(bytes((x ^ 0xFF) for x in b"@UTF"),pos,scan_limit)
        found=[x for x in (plain,masked) if x>=0]
        if not found: break
        off=min(found)
        try:
            candidate=r.read_utf(off)
            if candidate["table"].upper()=="CPK " and candidate["rows"]:
                header=candidate; header_offset=off; break
            parse_errors.append(f"0x{off:X}: unexpected table {candidate['table']}")
        except Exception as exc:
            parse_errors.append(f"0x{off:X}: {type(exc).__name__}: {exc}")
        pos=off+1
    if not header:
        # Preserve forensic header diagnostics as an artifact instead of guessing
        # the masking scheme or silently reporting a successful mapping.
        out=Path(a.out); out.mkdir(parents=True,exist_ok=True)
        def offsets(needle, limit=100):
            found=[]; start=0
            while len(found)<limit:
                at=data.find(needle,start)
                if at<0: break
                found.append(at); start=at+1
            return found
        signatures={
            "plain_UTF": offsets(b"@UTF"),
            "xor_FF_UTF": offsets(bytes((x ^ 0xFF) for x in b"@UTF")),
            "plain_CPK": offsets(b"CPK "),
            "plain_TOC": offsets(b"TOC "),
            "plain_ITOC": offsets(b"ITOC"),
            "plain_GTOC": offsets(b"GTOC"),
            "plain_ETOC": offsets(b"ETOC")
        }
        diagnostic={
            "file":path.name,"file_size":len(data),
            "first_256_bytes_hex":data[:256].hex(" "),
            "first_256_bytes_ascii":"".join(chr(x) if 32<=x<127 else "." for x in data[:256]),
            "signature_offsets_entire_file":signatures,
            "utf_candidates_first_1mib":parse_errors,
            "note":"No supported UTF header signature detected. Raw header and signature offsets are diagnostic only; no TOC mapping was produced."
        }
        (out/"cpk-header-diagnostic.json").write_text(json.dumps(diagnostic,indent=2),encoding="utf-8")
        print(json.dumps({k:v for k,v in diagnostic.items() if k!="first_256_bytes_hex"},indent=2))
        raise SystemExit("CPK header format not recognized; diagnostic artifact was written.")
    row=header["rows"][0] if header["rows"] else {}
    result={"file":path.name,"file_size":len(data),"signature":"CPK ","header_offset":header_offset,"header_table":header["table"],"header_fields":row,"toc_tables":[]}
    # Header fields identify TOC location and size. CPK files commonly store TocOffset/TocSize.
    toc_off=row.get("TocOffset"); toc_size=row.get("TocSize")
    if isinstance(toc_off,int) and toc_off>=0 and toc_off+4<=len(data) and data[toc_off:toc_off+4] in (b"@UTF", bytes((x ^ 0xFF) for x in b"@UTF")):
        toc=r.read_utf(toc_off)
        result["toc_tables"].append(toc)
    else:
        result["toc_status"]="TOC not located from CPK header TocOffset; header values recorded for format review."
        result["toc_offset"]=toc_off; result["toc_size"]=toc_size
    out=Path(a.out); out.mkdir(parents=True,exist_ok=True)
    (out/"cpk-map.json").write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding="utf-8")
    with (out/"cpk-header.csv").open("w",newline="",encoding="utf-8") as f:
        w=csv.writer(f); w.writerow(["field","value"])
        for k,v in row.items(): w.writerow([k,json.dumps(v,ensure_ascii=False) if isinstance(v,(dict,list)) else v])
    for i,t in enumerate(result["toc_tables"]):
        rows=t["rows"]
        if rows:
            keys=list(dict.fromkeys(k for rr in rows for k in rr))
            with (out/f"toc-{i+1}.csv").open("w",newline="",encoding="utf-8") as f:
                w=csv.DictWriter(f,fieldnames=keys); w.writeheader(); w.writerows(rows)
    print(json.dumps({"file":path.name,"bytes":len(data),"header_table":header["table"],"header_fields":row,"toc_tables":[{"table":t["table"],"rows":len(t["rows"]),"columns":t["columns"]} for t in result["toc_tables"]],"toc_status":result.get("toc_status","parsed")},indent=2))
if __name__=="__main__": main()
