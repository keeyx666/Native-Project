#!/usr/bin/env python3
"""Read-only inventory of WESYS-wrapped per-player FACE DIF/model pairs."""
from __future__ import annotations
import argparse, base64, hashlib, json, struct, zlib
from pathlib import Path
import xml.etree.ElementTree as ET

def decode_wesys(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[4:8] != b"ESYS":
        raise ValueError("face.xml is not a recognised WESYS wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    declared_size = int.from_bytes(raw[12:16], "big")
    payload = raw[16:]
    if compressed_size != len(payload):
        raise ValueError(f"compressed-size mismatch: declared={compressed_size}, actual={len(payload)}")
    dec = zlib.decompressobj()
    decoded = dec.decompress(payload) + dec.flush()
    if not dec.eof:
        raise ValueError("WESYS zlib stream did not reach EOF")
    if len(decoded) != declared_size:
        raise ValueError(f"decoded-size mismatch: declared={declared_size}, actual={len(decoded)}")
    return decoded

def inspect_xml(path: Path):
    row = {"xml": str(path)}
    try:
        xml_bytes = decode_wesys(path.read_bytes())
        root = ET.fromstring(xml_bytes)
        dif_nodes = [n for n in root.iter() if n.tag.split("}")[-1].lower() == "dif"]
        if not dif_nodes:
            row["dif_status"] = "no_dif_element"
            return row
        encoded = "".join((dif_nodes[0].text or "").split())
        raw = base64.b64decode(encoded, validate=True)
        row.update({
            "dif_status": "decoded_base64",
            "xml_wrapper": "WESYS",
            "xml_bytes": len(xml_bytes),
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
        "errors":sum(r.get("dif_status")=="error" for r in rows),
        "warning":"Co-location is not proof of semantic pairing; DIF remains opaque."
    }
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"pairs":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
