#!/usr/bin/env python3
"""Inventory body-related CPK directory entries without guessing mesh semantics."""
from __future__ import annotations
import argparse, json, re
from pathlib import Path

BODY_RE = re.compile(r"(^|/)(body|torso|chest|neck|shoulder|arm|hand|thigh|leg|skin|muscle|upper|lower|trunk)([^/]*)(/|$)|(^|/)[^/]*(upperbody|lowerbody|fullbody|torso|chest|bodymesh|bodypart)[^/]*(/|$)", re.I)
MODEL_RE = re.compile(r"\.(model|fmdl|skl|mtl|dds|ftex|bin)$", re.I)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("report", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    a = ap.parse_args()
    src = json.loads(a.report.read_text(encoding="utf-8"))
    rows = []
    for e in src.get("directory_entries", []):
        path = str(e.get("path", "")).replace("\\", "/").lstrip("/")
        if not BODY_RE.search(path) or not MODEL_RE.search(path):
            continue
        rows.append({
            "path": path,
            "extension": Path(path).suffix.lower(),
            "file_size": e.get("file_size"),
            "extract_size": e.get("extract_size"),
            "file_offset": e.get("file_offset"),
            "id": e.get("id"),
            "stored_uncompressed": e.get("file_size") == e.get("extract_size"),
            "status": "candidate_path_only"
        })
    rows.sort(key=lambda x: (x["path"].lower(), x.get("id") or 0))
    summary = {
        "source_cpk": src.get("file"),
        "directory_entries_scanned": src.get("directory_entry_count", 0),
        "body_related_candidates": len(rows),
        "candidates": rows,
        "limitations": "Path/name and directory metadata only. Does not prove a mesh contains torso geometry, skinning, material links, or correct rig assignment."
    }
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps({"source_cpk": summary["source_cpk"], "candidates": len(rows), "output": str(a.output)}))

if __name__ == "__main__":
    main()
