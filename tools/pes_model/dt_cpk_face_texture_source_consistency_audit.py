#!/usr/bin/env python3
"""Cross-check FACE texture extraction bytes against the recorded CPK entry audit."""
from __future__ import annotations
import argparse, hashlib, json, zipfile
from collections import Counter
from pathlib import Path

TARGET_FAMILIES = {"eye_occlusion.dds", "face_normal.dds"}
AUDIT_NAME = "dt-cpk-face-asset-entry-byte-audit.json"

def audit_archive(archive: str | Path) -> dict:
    with zipfile.ZipFile(archive) as zf:
        audit = json.loads(zf.read(AUDIT_NAME))
        entries = [e for e in audit["entries"] if e.get("family") in TARGET_FAMILIES]
        results = []
        for entry in entries:
            extracted_path = "extracted/" + entry["extracted_path"]
            try:
                payload = zf.read(extracted_path)
                read_error = None
            except KeyError:
                payload, read_error = b"", "missing_extracted_entry"
            digest = hashlib.sha256(payload).hexdigest() if read_error is None else None
            results.append({
                "family": entry["family"], "source_cpk": entry["source_cpk"],
                "entry_path": entry["entry_path"], "extracted_path": extracted_path,
                "read_error": read_error,
                "actual_size": len(payload) if read_error is None else None,
                "size_matches_file_size": read_error is None and len(payload) == entry["file_size"],
                "size_matches_extract_size": read_error is None and len(payload) == entry["extract_size"],
                "size_matches_audit_extracted_size": read_error is None and len(payload) == entry["extracted_size"],
                "sha256_matches_audit": read_error is None and digest == entry["extracted_sha256"],
                "source_range_confirmed": entry.get("status") == "exact_source_bytes_confirmed"
                    and "file_offset_from_cpk_start" in entry.get("matching_offset_bases", []),
            })
    family_summary = {}
    for family in sorted(TARGET_FAMILIES):
        subset = [r for r in results if r["family"] == family]
        family_summary[family] = {
            "count": len(subset),
            "source_range_confirmed": sum(r["source_range_confirmed"] for r in subset),
            "size_matches_file_size": sum(r["size_matches_file_size"] for r in subset),
            "size_matches_extract_size": sum(r["size_matches_extract_size"] for r in subset),
            "size_matches_audit_extracted_size": sum(r["size_matches_audit_extracted_size"] for r in subset),
            "sha256_matches_audit": sum(r["sha256_matches_audit"] for r in subset),
            "read_errors": dict(Counter(r["read_error"] for r in subset if r["read_error"])),
        }
    return {
        "archive": str(archive), "target_entry_count": len(results),
        "family_summaries": family_summary,
        "all_checks_pass": bool(results) and all(
            r["read_error"] is None and r["size_matches_file_size"]
            and r["size_matches_extract_size"] and r["size_matches_audit_extracted_size"]
            and r["sha256_matches_audit"] and r["source_range_confirmed"] for r in results
        ),
        "entries": results,
    }

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    result = audit_archive(args.archive)
    rendered = json.dumps(result, indent=2, sort_keys=True)
    if args.output:
        args.output.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)
    return 0 if result["all_checks_pass"] else 1

if __name__ == "__main__":
    raise SystemExit(main())
