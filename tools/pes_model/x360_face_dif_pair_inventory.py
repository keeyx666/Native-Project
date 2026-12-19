#!/usr/bin/env python3
"""Build a read-only inventory of per-player FACE DIF/model pairs.

The DIF payload is kept opaque. This tool records file pairing and byte-level
metadata only; it does not assign field semantics or modify source assets.
"""
from __future__ import annotations
import argparse, base64, hashlib, json, re
from pathlib import Path
import xml.etree.ElementTree as ET

def inspect_xml(path: Path):
    row = {"xml": str(path)}
    try:
        root = ET.parse(path).getroot()
        dif_nodes = [n for n in root.iter() if n.tag.lower().endswith("dif")]
        if not dif_nodes:
            row["dif_status"] = "no_dif_element"
            return row
        raw = base64.b64decode("".join((dif_nodes[0].text or "").split()), validate=True)
        row.update({
            "dif_status": "decoded_base64",
            "dif_bytes": len(raw),
            "dif_sha256": hashlib.sha256(raw).hexdigest(),
            "dif_magic": raw[:4].decode("ascii", "replace"),
            "dif_version_be": int.from_bytes(raw[4:8], "big") if len(raw) >= 8 else None,
        })
    except Exception as exc:
        row["dif_status"] = "error"
        row["error"] = repr(exc)
    return row

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root", type=Path)
    ap.add_argument("--structure-report", type=Path)
    ap.add_argument("--output", type=Path, default=Path("face-dif-model-pairs.json"))
    a=ap.parse_args()
    structures={}
    if a.structure_report and a.structure_report.exists():
        try:
            for r in json.loads(a.structure_report.read_text()):
                structures[str(Path(r["path"]).resolve())]=r
        except Exception:
            pass
    rows=[]
    for xml in sorted(a.root.rglob("face.xml")):
        row=inspect_xml(xml)
        folder=xml.parent
        models=sorted(folder.glob("*.model"))
        row["models"]=[]
        for model in models:
            st=structures.get(str(model.resolve()), {})
            row["models"].append({
                "path":str(model),
                "bytes":model.stat().st_size,
                "structure_status":st.get("status","not_in_structure_report"),
                "structure_error":st.get("error")
            })
        row["player_folder"]=str(folder)
        row["pair_status"]=("dif_and_model_present" if row.get("dif_status")=="decoded_base64" and models else
                            "dif_without_model" if row.get("dif_status")=="decoded_base64" else
                            "model_without_decoded_dif" if models else "neither_validated")
        rows.append(row)
    summary={
        "xml_files":len(rows),
        "dif_decoded":sum(r.get("dif_status")=="decoded_base64" for r in rows),
        "dif_and_model_present":sum(r.get("pair_status")=="dif_and_model_present" for r in rows),
        "dif_without_model":sum(r.get("pair_status")=="dif_without_model" for r in rows),
        "dif_lengths":sorted({r["dif_bytes"] for r in rows if "dif_bytes" in r}),
        "unique_dif_hashes":len({r["dif_sha256"] for r in rows if "dif_sha256" in r}),
        "warning":"Pair presence is not proof that a model and DIF share semantics. Payload remains opaque."
    }
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"pairs":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
