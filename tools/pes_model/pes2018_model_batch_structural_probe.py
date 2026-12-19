#!/usr/bin/env python3
"""Batch structural probe for every decoded PES MODEL v19 file in a directory."""
from __future__ import annotations
import argparse, json
from pathlib import Path
from pes2018_model_structarray_probe import inspect

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("directory", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    a = ap.parse_args()
    files = sorted(a.directory.rglob("*.model"))
    results = []
    for path in files:
        row = {"file": str(path.relative_to(a.directory)), "size_bytes": path.stat().st_size}
        try:
            report = inspect(path)
            row.update({"status": "validated", "model_version": report["model_version"],
                        "bone_count": report["bone_name_count"],
                        "geometry_count": report["geometry_count"],
                        "mesh_count": report["mesh_count"],
                        "geometries": report["geometries"],
                        "meshes": report["meshes"]})
        except Exception as exc:
            row.update({"status": "rejected_or_unsupported", "reason": str(exc)[:500]})
        results.append(row)
    summary = {"files_seen": len(files),
               "validated": sum(x["status"] == "validated" for x in results),
               "rejected_or_unsupported": sum(x["status"] != "validated" for x in results),
               "models": results,
               "limitations": "Structural MODEL v19 checks only. Does not establish animation tracks, material semantics, visual correctness, or Android renderer readiness."}
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps({k: summary[k] for k in ("files_seen", "validated", "rejected_or_unsupported")}))
if __name__ == "__main__":
    main()
