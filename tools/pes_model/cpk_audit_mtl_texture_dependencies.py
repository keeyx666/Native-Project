#!/usr/bin/env python3
"""Read-only audit of MTL texture references and matching entries in a CRI CPK TOC."""
from __future__ import annotations
import argparse, hashlib, json, posixpath, re, struct, zlib
from pathlib import Path
import xml.etree.ElementTree as ET

TEXTURE_EXTS={".dds",".png",".tga",".bmp",".jpg",".jpeg",".ktx",".ktx2"}
REF_RE=re.compile(r"""(?i)(?:[^\s"'<>]+\.(?:dds|png|tga|bmp|jpe?g|ktx2?))""")

def decode_payload(raw: bytes):
    if len(raw)>=16 and raw[3:8]==b"WESYS":
        try: return zlib.decompress(raw[16:]), "wesys_zlib"
        except zlib.error as e: return None, "wesys_zlib_failed:"+str(e)
    return raw, "raw"

def strings_from_xml(data: bytes):
    try:
        root=ET.fromstring(data.decode("utf-8-sig"))
    except (UnicodeDecodeError, ET.ParseError):
        return None, []
    refs=set()
    for elem in root.iter():
        vals=list(elem.attrib.values())
        if elem.text: vals.append(elem.text)
        if elem.tail: vals.append(elem.tail)
        for val in vals:
            for match in REF_RE.findall(val):
                cleaned=match.strip().replace("\\","/")
                if Path(cleaned).suffix.lower() in TEXTURE_EXTS:
                    refs.add(cleaned)
    return root, sorted(refs)

def material_records(root):
    """Keep sampler/state ownership attached to its enclosing material node."""
    records=[]
    for material in root.iter():
        if material.tag.rsplit("}",1)[-1].lower() != "material":
            continue
        attrs={k.rsplit("}",1)[-1]:v for k,v in material.attrib.items()}
        record={"name":attrs.get("name"),"shader":attrs.get("shader"),"states":[],"samplers":[],"vectors":[]}
        def walk(node):
            for child in list(node):
                tag=child.tag.rsplit("}",1)[-1].lower()
                if tag=="material":
                    continue
                ca={k.rsplit("}",1)[-1]:v for k,v in child.attrib.items()}
                item={"tag":tag,"attributes":ca,"text":(child.text or "").strip()[:512]}
                if tag=="state": record["states"].append(item)
                elif tag=="sampler": record["samplers"].append(item)
                elif tag=="vector": record["vectors"].append(item)
                walk(child)
        walk(material)
        records.append(record)
    return records

def resolve_toc_reference(mtl_path, reference, by_path):
    """Resolve exact path first, then a unique case-insensitive TOC path."""
    mtl_dir=posixpath.dirname(mtl_path)
    ref=reference.replace("\\\\","/").replace("\\","/")
    candidates=[]
    if ref.startswith("/"):
        candidates.append(ref.lstrip("/"))
    else:
        candidates.append(posixpath.normpath(posixpath.join(mtl_dir,ref)))
        stripped=ref.lstrip("./")
        candidates.append(posixpath.normpath(stripped))
        if stripped.startswith("model/"):
            candidates.append(posixpath.normpath(posixpath.join("common/character1",stripped)))
    candidates=list(dict.fromkeys(p for p in candidates if p not in ("",".","..") and not p.startswith("../")))
    exact=[p for p in candidates if p in by_path]
    if exact:
        return candidates, exact, "resolved_exact_path"
    folded={}
    for path in by_path:
        folded.setdefault(path.casefold(),[]).append(path)
    insensitive=[]
    for candidate in candidates:
        insensitive.extend(folded.get(candidate.casefold(),[]))
    insensitive=sorted(set(insensitive))
    if len(insensitive)==1:
        return candidates, insensitive, "resolved_case_insensitive_path"
    if len(insensitive)>1:
        return candidates, insensitive, "ambiguous_case_insensitive_path"
    return candidates, [], "unresolved_path"

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("cpk",type=Path)
    ap.add_argument("inventory",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    inv=json.loads(a.inventory.read_text(encoding="utf-8"))
    entries=inv.get("directory_entries",[])
    by_path={e.get("path","").lstrip("/"):e for e in entries if e.get("path")}
    mtls=sorted(p for p in by_path if p.lower().endswith(".mtl"))
    size=a.cpk.stat().st_size
    results=[]; resolved=set(); unresolved=[]
    with a.cpk.open("rb") as src:
        for mtl in mtls:
            e=by_path[mtl]
            stored, unpack, rel=e.get("file_size"),e.get("extract_size"),e.get("file_offset")
            row={"mtl_path":mtl,"toc_file_offset":rel,"stored_size":stored}
            if not all(isinstance(x,int) for x in (stored,unpack,rel)) or stored<0 or rel<0 or stored!=unpack:
                row["status"]="skipped_invalid_or_compressed_toc_entry"; results.append(row); continue
            off=0x800+rel
            if off+stored>size:
                row["status"]="out_of_bounds"; results.append(row); continue
            src.seek(off); raw=src.read(stored)
            payload,dec=decode_payload(raw)
            row["decode_status"]=dec
            if payload is None:
                row["status"]="decode_failed"; results.append(row); continue
            root,refs=strings_from_xml(payload)
            if root is None:
                row["status"]="not_parseable_xml"; row["payload_sha256"]=hashlib.sha256(payload).hexdigest()
                results.append(row); continue
            row["status"]="xml_parsed"; row["payload_sha256"]=hashlib.sha256(payload).hexdigest()
            row["texture_references"]=refs
            # Preserve ownership: samplers remain attached to their declaring material.
            row["material_records"]=material_records(root)
            if mtl.lower().endswith(("/face.mtl", "/facial.mtl")):
                material_nodes=[]
                for elem in root.iter():
                    tag=elem.tag.rsplit("}",1)[-1]
                    attrs={k.rsplit("}",1)[-1]:v for k,v in elem.attrib.items()}
                    if any(k.lower() in {"name","shader","type","texture","sampler","semantic","value"} for k in attrs):
                        material_nodes.append({"tag":tag,"attributes":attrs,
                            "text":(elem.text or "").strip()[:512]})
                row["material_sampler_structure"]=material_nodes
            bindings=[]
            for ref in refs:
                candidates,matches,match_status=resolve_toc_reference(mtl,ref,by_path)
                bindings.append({"reference":ref,"candidate_paths":candidates,"toc_matches":matches,
                                 "status":match_status})
                if matches: resolved.update(matches)
                else: unresolved.append({"mtl_path":mtl,"reference":ref,"candidates":candidates,
                                         "status":match_status})
            row["bindings"]=bindings
            results.append(row)
    unresolved_suggestions=[]
    for item in unresolved:
        basename=Path(item["reference"]).name.casefold()
        basename_matches=sorted(p for p in by_path if Path(p).name.casefold()==basename)
        unresolved_suggestions.append({**item,"case_insensitive_basename_matches":basename_matches})
    report={"source_cpk":a.cpk.name,"source_sha256":inv.get("sha256"),
            "toc_entry_count":len(entries),"mtl_entry_count":len(mtls),
            "mtl_xml_parsed_count":sum(r.get("status")=="xml_parsed" for r in results),
            "texture_reference_count":sum(len(r.get("texture_references",[])) for r in results),
            "unique_toc_texture_matches":sorted(resolved),"unresolved_references":unresolved_suggestions,
            "mtl_results":results,
            "limitations":"Read-only static XML scan. It reports explicit filename-like texture references only; shader/runtime-generated bindings, aliases, non-XML material formats, and semantic sampler interpretation are not inferred."}
    a.output.mkdir(parents=True,exist_ok=True)
    (a.output/"mtl_texture_dependency_report.json").write_text(json.dumps(report,indent=2),encoding="utf-8")
    focus_rows=[r for r in results if r.get("status")=="xml_parsed" and re.search(r"/(?:face|hair)/|hair",r["mtl_path"],re.I)]
    focus_paths=sorted({m for r in focus_rows for b in r.get("bindings",[]) for m in b.get("toc_matches",[])})
    focus_unresolved=[{"mtl_path":r["mtl_path"],"reference":b["reference"],"candidate_paths":b["candidate_paths"]}
        for r in focus_rows for b in r.get("bindings",[]) if not b.get("toc_matches")]
    print(json.dumps({
        "toc_entry_count":report["toc_entry_count"],
        "mtl_entry_count":report["mtl_entry_count"],
        "mtl_xml_parsed_count":report["mtl_xml_parsed_count"],
        "texture_reference_count":report["texture_reference_count"],
        "unique_toc_texture_match_count":len(report["unique_toc_texture_matches"]),
        "focus_mtl_count":len(focus_rows),
        "focus_texture_paths":focus_paths,
        "focus_unresolved_references":focus_unresolved,
        "eye_occlusion_material_sampler_structure":[
            {
                "mtl_path":r["mtl_path"],
                "texture_references":r.get("texture_references",[]),
                "bindings":r.get("bindings",[]),
                "material_records":r.get("material_records",[]),
                "material_sampler_structure":r.get("material_sampler_structure",[])
            }
            for r in results
            if r.get("mtl_path","").lower().endswith(("/face.mtl","/facial.mtl"))
        ],
        "eye_occlusion_basename_diagnostics":[
            {"mtl_path":u["mtl_path"],"reference":u["reference"],
             "case_insensitive_basename_matches":u["case_insensitive_basename_matches"]}
            for u in unresolved_suggestions
            if Path(u["reference"]).name.casefold() in {"eyeocclusion00.dds","eyeocclusion01.dds"}
        ]
    },indent=2))

if __name__=="__main__": main()
