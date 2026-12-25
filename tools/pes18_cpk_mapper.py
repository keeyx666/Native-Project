#!/usr/bin/env python3
"""Map PES 2018 CRI CPK metadata and export its TOC without extracting payloads."""
import argparse, csv, json, struct
from pathlib import Path

def utf_table(blob, expected=None, outer_offset=0):
    if blob[:4] != b"@UTF" or len(blob) < 32:
        raise ValueError("invalid inner @UTF header")
    magic, body_len, rows_off, strings_off, data_off, name_off, col_count, row_width, row_count = struct.unpack(">4sIIII IHHI", blob[:32])
    if body_len + 8 > len(blob):
        raise ValueError("UTF table length exceeds available bytes")
    body = blob[8:8+body_len]
    def cstr(area, offset):
        if offset >= len(area): raise ValueError("UTF string offset out of range")
        end=area.find(b"\0",offset)
        if end<0: raise ValueError("unterminated UTF string")
        return area[offset:end].decode("utf-8","replace")
    # CRI offsets are measured from the start of the UTF body (byte 8).
    strings=body[strings_off:]
    table_name=cstr(strings,name_off)
    if expected and table_name != expected:
        raise ValueError(f"expected {expected}, found {table_name}")
    p=32; cols=[]
    for _ in range(col_count):
        flags,name_idx=struct.unpack_from(">BI",blob,p); p+=5
        dtype=flags & 0x0f; storage=flags >> 4
        const=None
        if storage==3:
            const,p=read_value(blob,p,dtype,strings,body[data_off:])
        cols.append((cstr(strings,name_idx),dtype,storage,const))
    rows_blob=body[rows_off:]
    data=body[data_off:]
    rows=[]
    for ri in range(row_count):
        rp=ri*row_width; row={}
        for name,dtype,storage,const in cols:
            if storage==1: val=None
            elif storage==3: val=const
            elif storage==5: val,rp=read_value(rows_blob,rp,dtype,strings,data)
            else: raise ValueError(f"unsupported storage {storage}")
            row[name]=val
        rows.append(row)
    return {"table":table_name,"base_offset":outer_offset,"row_count":row_count,"columns":[{"name":n,"type":t,"storage":s} for n,t,s,_ in cols],"rows":rows}

def read_value(buf,p,dtype,strings,data):
    # CRI UTF types 0..9 include both signed and unsigned integer widths,
    # float32 and float64. Keep the full type coverage from the earlier
    # PES18 CPK mapper branch; rejecting signed columns can hide valid TOCs.
    fmt={
        0:">B", 1:">b", 2:">H", 3:">h", 4:">I",
        5:">i", 6:">Q", 7:">q", 8:">f", 9:">d",
    }
    if dtype in fmt:
        f=fmt[dtype]; size=struct.calcsize(f)
        if p<0 or p+size>len(buf): raise ValueError("truncated UTF numeric value")
        return struct.unpack_from(f,buf,p)[0],p+size
    if dtype==10:
        if p<0 or p+4>len(buf): raise ValueError("truncated UTF string reference")
        off=struct.unpack_from(">I",buf,p)[0]
        if off>=len(strings): raise ValueError("UTF string offset out of range")
        end=strings.find(b"\0",off)
        if end<0: raise ValueError("unterminated row string")
        return strings[off:end].decode("utf-8","replace"),p+4
    if dtype==11:
        if p<0 or p+8>len(buf): raise ValueError("truncated UTF data reference")
        off,size=struct.unpack_from(">II",buf,p)
        if off>len(data) or size>len(data)-off:
            raise ValueError("UTF data reference outside data area")
        return {"offset":off,"size":size},p+8
    raise ValueError(f"unsupported UTF datum type {dtype}")
def read_uncompressed_toc_entry(src, offset, stored_size, extract_size, archive_size, label):
    """Read a TOC payload only when its stored and expanded sizes prove it is raw."""
    if stored_size <= 0 or extract_size <= 0 or offset < 0 or offset + stored_size > archive_size:
        raise ValueError(
            f"invalid bounds for {label}: offset={offset}, stored={stored_size}, expanded={extract_size}"
        )
    if stored_size != extract_size:
        return None
    src.seek(offset)
    payload = src.read(stored_size)
    if len(payload) != stored_size:
        raise ValueError(f"short read extracting {label}")
    return payload


def decrypt_utf(data):
    # PES CPK wraps UTF in a 16-byte little-endian CPK/TOC header.
    if len(data)<16: raise ValueError("truncated outer CPK header")
    name,unknown,length=struct.unpack("<4sIQ",data[:16])
    if name not in (b"CPK ",b"TOC ",b"ITOC",b"ETOC"):
        raise ValueError(f"unexpected outer table magic {name!r}")
    if length>len(data)-16: raise ValueError("outer UTF payload exceeds file bounds")
    enc=data[16:16+length]
    if enc[:4]==b"@UTF": plain=enc
    else:
        m=0x5f; t=0x15; out=bytearray(len(enc))
        for i,v in enumerate(enc):
            out[i]=v ^ (m & 0xff); m=(m*t)&0xff
        plain=bytes(out)
    return name.decode("ascii"),utf_table(plain,outer_offset=0),unknown,length

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("cpk"); ap.add_argument("--out",default="output")
    a=ap.parse_args(); path=Path(a.cpk); size=path.stat().st_size
    with path.open("rb") as f:
        head=f.read(16)
        if len(head)<16: raise SystemExit("truncated CPK")
        magic,unknown,length=struct.unpack("<4sIQ",head)
        if magic!=b"CPK ": raise SystemExit(f"not a CPK: {magic!r}")
        f.seek(0); header_bytes=f.read(16+length)
    outer,header,unknown,length=decrypt_utf(header_bytes)
    row=header["rows"][0] if header["rows"] else {}
    result={"file":path.name,"file_size":size,"outer_magic":outer,"header_unknown":unknown,"header_length":length,"header":header,"toc":None}
    toc_off=row.get("TocOffset")
    if isinstance(toc_off,int) and 0<=toc_off<size:
        with path.open("rb") as f:
            f.seek(toc_off); outer_head=f.read(16)
            if len(outer_head)==16:
                tmagic,_,tlen=struct.unpack("<4sIQ",outer_head)
                if tmagic==b"TOC " and tlen<=size-toc_off-16:
                    f.seek(toc_off); tb=f.read(16+tlen)
                    _,toc,_,_=decrypt_utf(tb)
                    result["toc"]=toc
    out=Path(a.out); out.mkdir(parents=True,exist_ok=True)
    (out/"cpk-map.json").write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding="utf-8")
    with (out/"cpk-header.csv").open("w",newline="",encoding="utf-8") as f:
        w=csv.writer(f); w.writerow(["field","value"])
        for k,v in row.items(): w.writerow([k,json.dumps(v,ensure_ascii=False) if isinstance(v,(dict,list)) else v])
    if result["toc"]:
        rows=result["toc"]["rows"]
        if rows:
            keys=list(dict.fromkeys(k for r in rows for k in r))
            with (out/"toc.csv").open("w",newline="",encoding="utf-8") as f:
                w=csv.DictWriter(f,fieldnames=keys); w.writeheader(); w.writerows(rows)
            # Extract only small appearance index files; do not unpack the full CPK.
            content_offset=row.get("ContentOffset")
            toc_base=min(int(content_offset),int(toc_off)) if isinstance(content_offset,int) and isinstance(toc_off,int) else None
            extracted=[]
            if isinstance(toc_base,int):
                with path.open("rb") as src:
                    for target in ("PlayerAppearance.bin","RefereeAppearance.bin"):
                        entry=next((x for x in rows if x.get("FileName")==target),None)
                        if not entry: continue
                        # CriPakTools-compatible TOC base: min(ContentOffset, TocOffset).
                        # FileOffset is relative to this base, not directly to ContentOffset.
                        off=toc_base+int(entry["FileOffset"])
                        length=int(entry.get("FileSize") or 0)
                        expanded=int(entry.get("ExtractSize") or 0)
                        payload=read_uncompressed_toc_entry(
                            src, off, length, expanded, size, target
                        )
                        info={"name":target,"offset":off,"stored_size":length,"extract_size":expanded}
                        if payload is None:
                            info["status"]="compressed_payload_not_decoded"
                            extracted.append(info)
                            continue
                        (out/target).write_bytes(payload)
                        info.update({"size":length,"first_32_bytes_hex":payload[:32].hex(" ")})
                        if target=="PlayerAppearance.bin":
                            if length%60:
                                info["status"]="invalid_record_geometry"
                            else:
                                # Player IDs are stored big-endian in PES appearance records.
                                ids=[struct.unpack_from(">I",payload,i)[0] for i in range(0,length,60)]
                                unique_ids=len(set(ids))
                                nonzero_ids=sum(value != 0 for value in ids)
                                info.update({"record_size":60,"record_count":len(ids),"unique_ids":unique_ids,
                                             "nonzero_ids":nonzero_ids,
                                             "first_20_ids":ids[:20],"last_10_ids":ids[-10:],
                                             "ids_strictly_increasing":all(x<y for x,y in zip(ids,ids[1:])),
                                             "id_endianness":"big"})
                                if unique_ids != len(ids) or nonzero_ids != len(ids):
                                    info["status"]="invalid_id_index"
                                else:
                                    info["status"]="parsed"
                                    with (out/"player-appearance-index.csv").open("w",newline="",encoding="utf-8") as pf:
                                        pw=csv.writer(pf); pw.writerow(["player_id","record_index","record_offset","appearance_data_hex"])
                                        for idx,pid in enumerate(ids):
                                            start=idx*60
                                            pw.writerow([pid,idx,start,payload[start+4:start+60].hex()])
                        else:
                            info["status"]="raw_extracted"
                        extracted.append(info)
            # Inspect three representative nested real-face CPKs without extracting their payloads.
            nested_reports=[]
            face_dir="common/character0/model/character/face/real"
            sample_names={"100117.cpk","100140.cpk","100148.cpk"}
            with path.open("rb") as src:
                for entry in rows:
                    if entry.get("DirName")!=face_dir or entry.get("FileName") not in sample_names:
                        continue
                    nested_off=toc_base+int(entry["FileOffset"])
                    nested_size=int(entry["FileSize"])
                    if nested_off<0 or nested_off+nested_size>size or nested_size<16:
                        raise ValueError(f"invalid nested face CPK bounds: {entry.get('FileName')}")
                    src.seek(nested_off); nested=src.read(nested_size)
                    if len(nested)!=nested_size: raise ValueError("short read nested face CPK")
                    nmagic,_,nhead_len=struct.unpack("<4sIQ",nested[:16])
                    if nmagic!=b"CPK " or nhead_len>len(nested)-16:
                        raise ValueError(f"nested face archive header invalid: {entry.get('FileName')}")
                    _,nh,_,_=decrypt_utf(nested[:16+nhead_len])
                    nr=nh["rows"][0] if nh["rows"] else {}
                    nto=nr.get("TocOffset")
                    nested_toc=None
                    if isinstance(nto,int) and 0<=nto+16<=len(nested):
                        tmagic,_,ntlen=struct.unpack("<4sIQ",nested[nto:nto+16])
                        if tmagic==b"TOC " and ntlen<=len(nested)-nto-16:
                            _,nested_toc,_,_=decrypt_utf(nested[nto:nto+16+ntlen])
                    nrows=nested_toc["rows"] if nested_toc else []
                    safe_id=entry["FileName"].replace(".cpk","")
                    extracted_nested=[]
                    if nrows:
                        nkeys=list(dict.fromkeys(k for rr in nrows for k in rr))
                        with (out/f"face-{safe_id}-toc.csv").open("w",newline="",encoding="utf-8") as nf:
                            nw=csv.DictWriter(nf,fieldnames=nkeys); nw.writeheader(); nw.writerows(nrows)
                        nested_content=nr.get("ContentOffset")
                        nested_base=min(int(nested_content),int(nto)) if isinstance(nested_content,int) and isinstance(nto,int) else None
                        selected={"face.xml","face.mtl","hair.mtl","face_high_x360.model","hair_high_x360.model","hair_d_x360.model","face.dds","face_normal.dds","face_specular_roughness.dds","hair_parts_col.dds","hair_parts_spe.dds"}
                        if nested_base is not None:
                            for ne in nrows:
                                fn=ne.get("FileName")
                                if fn not in selected: continue
                                noff=nested_base+int(ne["FileOffset"])
                                nsize=int(ne["FileSize"])
                                if nsize<=0 or noff<0 or noff+nsize>len(nested):
                                    raise ValueError(f"invalid nested asset bounds: {safe_id}/{fn}")
                                payload=nested[noff:noff+nsize]
                                target=out/"sample-face-assets"/safe_id/fn
                                target.parent.mkdir(parents=True,exist_ok=True)
                                target.write_bytes(payload)
                                extracted_nested.append({"file":fn,"size":nsize,"signature_hex":payload[:16].hex(" ")})
                    nested_reports.append({
                        "face_cpk":entry["FileName"],"outer_offset":nested_off,"archive_size":nested_size,
                        "header_fields":nr,"toc_entry_count":len(nrows),
                        "toc_entries":[{"directory":rr.get("DirName"),"file":rr.get("FileName"),"size":rr.get("FileSize"),"extract_size":rr.get("ExtractSize")} for rr in nrows],
                        "extracted_sample_assets":extracted_nested
                    })
            (out/"sample-face-cpk-inspection.json").write_text(json.dumps(nested_reports,indent=2,ensure_ascii=False),encoding="utf-8")
            result["sample_face_cpk_inspection"]=nested_reports
            result["extracted_index_files"]=extracted
            (out/"cpk-map.json").write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding="utf-8")
    print(json.dumps({"file":path.name,"bytes":size,"header_table":header["table"],"header_fields":row,"toc_rows":result["toc"]["row_count"] if result["toc"] else 0,"extracted_index_files":result.get("extracted_index_files",[])},indent=2))
if __name__=="__main__": main()
