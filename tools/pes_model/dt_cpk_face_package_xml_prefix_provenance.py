#!/usr/bin/env python3
"""Cross-reference FACE package XML declarations, CPK entry ranges, and WESYS prefixes."""
from __future__ import annotations
import argparse, hashlib, json, struct, zlib
from collections import Counter, defaultdict
from pathlib import Path
import xml.etree.ElementTree as ET

def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def strict_wesys_xml(raw: bytes):
    if len(raw)<16 or raw[3:8]!=b"WESYS":
        return None, {"status":"no_byte_zero_wesys"}
    comp=int.from_bytes(raw[8:12],"big")
    expected=int.from_bytes(raw[12:16],"big")
    if comp != len(raw)-16:
        return None, {"status":"compressed_length_mismatch","declared_compressed":comp,"available":len(raw)-16}
    dec=zlib.decompressobj()
    try:
        out=dec.decompress(raw[16:])+dec.flush()
    except zlib.error as exc:
        return None, {"status":"zlib_error","error":str(exc)}
    meta={"declared_compressed":comp,"declared_decoded":expected,
          "actual_decoded":len(out),"zlib_eof":dec.eof,
          "unused_data_bytes":len(dec.unused_data),"unconsumed_tail_bytes":len(dec.unconsumed_tail)}
    if not dec.eof or dec.unused_data or dec.unconsumed_tail or len(out)!=expected:
        return None, {**meta,"status":"incomplete_or_size_mismatch"}
    try:
        root=ET.fromstring(out)
    except ET.ParseError as exc:
        return None, {**meta,"status":"xml_parse_error","error":str(exc)}
    return root, {**meta,"status":"strict_xml_complete","decoded_sha256":sha(out)}

def inspect_package(xml_path: Path, root: Path):
    raw=xml_path.read_bytes()
    xml, stream=strict_wesys_xml(raw)
    rel=str(xml_path.relative_to(root))
    row={"face_xml":rel,"package":xml_path.parents[4].name if len(xml_path.parents)>4 else None,
         "player_id":xml_path.parent.name,"stream":stream,"model_declarations":[]}
    if xml is None:
        return row
    for node in xml.findall(".//model"):
        model_path=node.attrib.get("path","")
        material=node.attrib.get("material","")
        matches=sorted(str(p.relative_to(xml_path.parent)) for p in xml_path.parent.glob(model_path.removeprefix("./"))) if model_path else []
        if material.startswith("./"):
            material_status="local_present" if (xml_path.parent/material[2:]).is_file() else "local_missing"
        else:
            material_status="external_shared_reference" if material else "not_declared"
        row["model_declarations"].append({
            "level":node.attrib.get("level"),"type":node.attrib.get("type"),
            "path":model_path,"resolved_local_files":matches,
            "resolved_count":len(matches),"material":material,
            "material_status":material_status})
    return row

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--extracted-root",type=Path,required=True)
    ap.add_argument("--source-cpk-root",type=Path,required=True)
    ap.add_argument("--entry-audit",type=Path,required=True)
    ap.add_argument("--prefix-report",type=Path,required=True)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    entry_report=json.loads(a.entry_audit.read_text(encoding="utf-8"))
    prefix_report=json.loads(a.prefix_report.read_text(encoding="utf-8"))
    entries={x["extracted_path"]:x for x in entry_report.get("entries",[]) if x.get("extracted_path")}
    prefix_rows=prefix_report.get("files",[])
    prefix_checks=[]
    for p in prefix_rows:
        rel=p["path"]; e=entries.get(rel)
        row={"path":rel,"prefix_length":p["prefix_length"],"prefix_sha256":p["prefix_sha256"]}
        if e is None:
            row.update({"status":"missing_entry_audit"})
        else:
            extracted=(a.extracted_root/rel).read_bytes()
            source_path=a.source_cpk_root/e["source_cpk"]
            source=source_path.read_bytes()
            off=e["file_offset"]; n=p["prefix_length"]
            matches=off>=0 and off+n<=len(source) and extracted[:n]==source[off:off+n]
            row.update({"source_cpk":e["source_cpk"],"source_cpk_sha256":e["source_cpk_sha256"],
                        "entry_file_offset":off,"content_offset":e["content_offset"],
                        "entry_file_size":e["file_size"],"entry_status":e["status"],
                        "prefix_source_range_match":matches,
                        "prefix_absolute_range":[off,off+n] if matches else None,
                        "entry_starts_after_cpk_header":off>0})
            row["status"]="prefix_exact_source_bytes_confirmed" if matches and e["status"]=="exact_source_bytes_confirmed" else "prefix_source_range_unconfirmed"
        prefix_checks.append(row)
    packages=[]
    for p in sorted(a.extracted_root.rglob("face.xml")):
        packages.append(inspect_package(p,a.extracted_root))
    package_by_cpk=defaultdict(set)
    for p in packages:
        package_by_cpk[p["package"]].add(p["player_id"])
    declarations=[d for p in packages for d in p["model_declarations"]]
    summary={
        "prefix_file_count":len(prefix_checks),
        "prefix_exact_source_bytes_confirmed":sum(x["status"]=="prefix_exact_source_bytes_confirmed" for x in prefix_checks),
        "prefix_source_unconfirmed":sum(x["status"]!="prefix_exact_source_bytes_confirmed" for x in prefix_checks),
        "prefix_entry_starts_after_cpk_header":sum(x.get("entry_starts_after_cpk_header",False) for x in prefix_checks),
        "prefix_length_counts":dict(Counter(str(x["prefix_length"]) for x in prefix_checks)),
        "face_package_count":len(packages),
        "strict_face_xml_count":sum(x["stream"].get("status")=="strict_xml_complete" for x in packages),
        "package_to_player_cardinality":{k:len(v) for k,v in sorted(package_by_cpk.items())},
        "model_declaration_count":len(declarations),
        "model_type_counts":dict(Counter(x.get("type") for x in declarations)),
        "declaration_path_counts":dict(Counter(x.get("path") for x in declarations)),
        "declarations_with_local_file_match":sum(x["resolved_count"]>0 for x in declarations),
        "local_material_present_count":sum(x["material_status"]=="local_present" for x in declarations),
        "external_shared_material_reference_count":sum(x["material_status"]=="external_shared_reference" for x in declarations),
        "unresolved_model_declarations":[{"player_id":p["player_id"],"declaration":d} for p in packages for d in p["model_declarations"] if d["resolved_count"]==0]
    }
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"prefix_source_checks":prefix_checks,"packages":packages},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
