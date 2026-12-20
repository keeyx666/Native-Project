#!/usr/bin/env python3
"""Audit FACE DT CPK entry boundaries against embedded WESYS offsets."""
from __future__ import annotations
import argparse, collections, hashlib, json, zipfile
from pathlib import Path

ENTRY_AUDIT = "dt-cpk-face-asset-entry-byte-audit.json"
WESYS_INVENTORY = "dt-cpk-wesys-segment-inventory.json"
TARGETS = {"eye_occlusion.dds", "face_normal.dds"}

def audit(archive: str | Path) -> dict:
    with zipfile.ZipFile(archive) as zf:
        entries = json.loads(zf.read(ENTRY_AUDIT))["entries"]
        inventory = json.loads(zf.read(WESYS_INVENTORY))["files"]
        by_path = {item["path"]: item for item in inventory}
        selected = [e for e in entries if e["family"] in TARGETS]
        rows = []
        for entry in selected:
            cpk_name = entry["source_cpk"]
            raw_cpk = zf.read("nested-cpk-source/" + cpk_name)
            start, end = entry["file_offset"], entry["file_offset"] + entry["file_size"]
            if end > len(raw_cpk):
                raise ValueError(f"CPK entry out of bounds: {entry['entry_path']}")
            raw_range = raw_cpk[start:end]
            extracted = zf.read("extracted/" + entry["extracted_path"])
            if raw_range != extracted:
                raise ValueError(f"raw CPK range differs from extraction: {entry['entry_path']}")
            item = by_path.get(entry["extracted_path"])
            segments = item.get("segments", []) if item else []
            if len(segments) > 1:
                raise ValueError("unexpected multiple WESYS segments in target")
            header_offset = segments[0]["header_offset"] if segments else None
            previous = [x for x in entries if x["source_cpk"] == cpk_name and x["file_offset"] + x["file_size"] <= start]
            following = [x for x in entries if x["source_cpk"] == cpk_name and x["file_offset"] >= end]
            prev = max(previous, key=lambda x: x["file_offset"] + x["file_size"], default=None)
            nxt = min(following, key=lambda x: x["file_offset"], default=None)
            prefix = extracted[:header_offset] if header_offset is not None else b""
            rows.append({
                "source_cpk": cpk_name, "family": entry["family"], "entry_path": entry["entry_path"],
                "cpk_file_offset": start, "cpk_file_offset_mod_4096": start % 4096,
                "entry_size": entry["file_size"], "entry_end": end,
                "wesys_header_offset": header_offset, "embedded_prefix_length": header_offset,
                "embedded_prefix_sha256": hashlib.sha256(prefix).hexdigest() if prefix else None,
                "raw_cpk_range_matches_extracted": True,
                "previous_manifest_entry_gap": start - (prev["file_offset"] + prev["file_size"]) if prev else None,
                "previous_manifest_entry_family": prev["family"] if prev else None,
                "next_manifest_entry_gap": nxt["file_offset"] - end if nxt else None,
                "next_manifest_entry_family": nxt["family"] if nxt else None,
            })
    summaries = {}
    for family in sorted(TARGETS):
        subset = [r for r in rows if r["family"] == family]
        gaps = [r["previous_manifest_entry_gap"] for r in subset if r["previous_manifest_entry_gap"] is not None]
        summaries[family] = {
            "entries": len(subset),
            "wesys_header_offsets": dict(collections.Counter(str(r["wesys_header_offset"]) for r in subset)),
            "cpk_entry_offset_mod_4096": dict(collections.Counter(str(r["cpk_file_offset_mod_4096"]) for r in subset)),
            "raw_cpk_ranges_matching_extraction": sum(r["raw_cpk_range_matches_extracted"] for r in subset),
            "previous_entry_gap_range": [min(gaps), max(gaps)] if gaps else None,
        }
    offsets = [r["wesys_header_offset"] for r in rows if r["wesys_header_offset"] is not None]
    gaps = [r["previous_manifest_entry_gap"] for r in rows if r["previous_manifest_entry_gap"] is not None]
    return {
        "scope": "FACE DT CPK only; original assets read-only; no Body Global; no decoding or GLB export",
        "entry_count": len(rows), "all_raw_cpk_ranges_match_extracted": bool(rows) and all(r["raw_cpk_range_matches_extracted"] for r in rows),
        "observed_wesys_offsets": dict(collections.Counter(str(x) for x in offsets)),
        "previous_manifest_entry_gap_range": [min(gaps), max(gaps)] if gaps else None,
        "family_summaries": summaries, "rows": rows,
    }

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    result = audit(args.archive)
    rendered = json.dumps(result, indent=2, sort_keys=True)
    if args.output:
        args.output.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)
    return 0 if result["all_raw_cpk_ranges_match_extracted"] and result["entry_count"] == 58 else 1

if __name__ == "__main__":
    raise SystemExit(main())
