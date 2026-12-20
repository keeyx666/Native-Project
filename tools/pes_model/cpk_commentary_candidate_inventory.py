#!/usr/bin/env python3
"""Read-only filter for PES2018 CPK directory entries that may contain match commentary audio."""
from __future__ import annotations
import argparse, json
from pathlib import Path

KEYWORDS = ("comment", "commentary", "announcer", "実況", "実況音声", "voice", "speech",
            "sound", "audio", "stadium", "crowd", "chant", "callname", "playername",
            "match", "goal", "referee", "narrat", "実況")

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("reports", nargs="+", type=Path)
    ap.add_argument("--output", required=True, type=Path)
    args = ap.parse_args()
    results = []
    for report_path in args.reports:
        data = json.loads(report_path.read_text(encoding="utf-8"))
        entries = data.get("directory_entries", [])
        hits = []
        for entry in entries:
            path = str(entry.get("path", ""))
            low = path.lower()
            matched = [k for k in KEYWORDS if k.lower() in low]
            if matched:
                hits.append({**entry, "matched_terms": matched})
        results.append({
            "cpk": data.get("file"),
            "cpk_size_bytes": data.get("size_bytes"),
            "cpk_sha256": data.get("sha256"),
            "directory_entry_count": data.get("directory_entry_count"),
            "candidate_count": len(hits),
            "candidates": hits,
            "limitations": "Filename/path heuristic only. Candidates are not confirmed commentary; archive payloads have not been extracted, decoded, or auditioned."
        })
    args.output.write_text(json.dumps({"reports": results}, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps({"output": str(args.output), "cpks": len(results),
                      "candidate_counts": {r["cpk"]: r["candidate_count"] for r in results}}))

if __name__ == "__main__":
    main()
