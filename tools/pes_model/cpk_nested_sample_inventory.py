#!/usr/bin/env python3
"""Extract a bounded sample of nested CPK files from an outer CPK inventory."""
from __future__ import annotations
import argparse, json, subprocess, sys
from pathlib import Path

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("outer_cpk", type=Path)
    ap.add_argument("inventory", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    ap.add_argument("--limit", type=int, default=20)
    ap.add_argument("--scan-mb", type=int, default=16)
    a = ap.parse_args()
    report = json.loads(a.inventory.read_text(encoding="utf-8"))
    rows = [r for r in report.get("directory_entries", [])
            if str(r.get("path", "")).lower().endswith(".cpk")
            and isinstance(r.get("file_offset"), int)
            and isinstance(r.get("file_size"), int)]
    a.output.mkdir(parents=True, exist_ok=True)
    results = []
    with a.outer_cpk.open("rb") as src:
        for row in rows[:a.limit]:
            name = Path(row["path"]).name
            nested = a.output / name
            src.seek(row["file_offset"])
            blob = src.read(row["file_size"])
            if len(blob) != row["file_size"]:
                results.append({"path": row["path"], "status": "short_read",
                                "expected": row["file_size"], "actual": len(blob)})
                continue
            nested.write_bytes(blob)
            out = a.output / (name + ".json")
            cmd = [sys.executable, str(Path(__file__).with_name("cpk_utf_inventory.py")),
                   str(nested), "--output", str(out), "--scan-mb", str(a.scan_mb)]
            proc = subprocess.run(cmd, capture_output=True, text=True)
            item = {"path": row["path"], "size_bytes": row["file_size"],
                    "status": "parsed" if proc.returncode == 0 else "parser_error",
                    "report": out.name if proc.returncode == 0 else None,
                    "stderr": proc.stderr[-2000:] if proc.returncode else ""}
            if proc.returncode == 0:
                nested_report = json.loads(out.read_text(encoding="utf-8"))
                item["directory_entry_count"] = nested_report.get("directory_entry_count", 0)
                item["entries"] = nested_report.get("directory_entries", [])
                item["tables"] = nested_report.get("tables", [])
            results.append(item)
            nested.unlink(missing_ok=True)
    summary = {"outer_cpk": a.outer_cpk.name, "sample_limit": a.limit,
               "sampled_count": len(results), "results": results,
               "limitations": "Bounded sample only; no decompression of nested payloads. Extend sample after validating this pass."}
    (a.output / "nested-cpk-sample.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps({"sampled": len(results), "output": str(a.output / "nested-cpk-sample.json"),
                      "parsed": sum(x["status"] == "parsed" for x in results)}))
if __name__ == "__main__":
    main()
