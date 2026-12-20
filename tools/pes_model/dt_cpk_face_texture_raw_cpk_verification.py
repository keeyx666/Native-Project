#!/usr/bin/env python3
"""Verify FACE texture bytes directly against nested raw CPK source files."""
from __future__ import annotations
import argparse, hashlib, json, zipfile
from collections import Counter
from pathlib import Path

TARGET_FAMILIES = {"eye_occlusion.dds", "face_normal.dds"}
MANIFEST = "dt-cpk-face-asset-entry-byte-audit.json"
SOURCE_PREFIX = "nested-cpk-source/"
EXTRACTED_PREFIX = "extracted/"

def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def audit_archive(archive: str | Path) -> dict:
    with zipfile.ZipFile(archive) as zf:
        manifest = json.loads(zf.read(MANIFEST))
        entries = [e for e in manifest["entries"] if e.get("family") in TARGET_FAMILIES]
        source_cache: dict[str, tuple[bytes, str, str | None]] = {}
        results = []
        for entry in entries:
            source_name = SOURCE_PREFIX + entry["source_cpk"]
            if source_name not in source_cache:
                try:
                    source_bytes = zf.read(source_name)
                    source_cache[source_name] = (source_bytes, sha256(source_bytes), None)
                except KeyError:
                    source_cache[source_name] = (b"", "", "missing_raw_cpk")
            source_bytes, source_hash, source_error = source_cache[source_name]
            offset = entry["file_offset"]
            size = entry["file_size"]
            in_bounds = source_error is None and offset >= 0 and size >= 0 and offset + size <= len(source_bytes)
            raw_entry = source_bytes[offset:offset + size] if in_bounds else b""
            extracted_name = EXTRACTED_PREFIX + entry["extracted_path"]
            try:
                extracted = zf.read(extracted_name)
                extract_error = None
            except KeyError:
                extracted = b""
                extract_error = "missing_extracted_entry"
            raw_hash = sha256(raw_entry) if in_bounds else None
            extracted_hash = sha256(extracted) if extract_error is None else None
            results.append({
                "family": entry["family"], "source_cpk": entry["source_cpk"],
                "source_cpk_size": len(source_bytes) if source_error is None else None,
                "source_cpk_sha256": source_hash if source_error is None else None,
                "source_cpk_hash_matches_manifest": source_error is None and source_hash == entry["source_cpk_sha256"],
                "file_offset": offset, "file_size": size, "source_range_in_bounds": in_bounds,
                "raw_entry_sha256": raw_hash, "extracted_sha256": extracted_hash,
                "raw_entry_hash_matches_manifest": in_bounds and raw_hash == entry["extracted_sha256"],
                "raw_entry_equals_extracted": in_bounds and extract_error is None and raw_entry == extracted,
                "extract_error": extract_error, "source_error": source_error,
            })
    family_summary = {}
    for family in sorted(TARGET_FAMILIES):
        subset = [r for r in results if r["family"] == family]
        family_summary[family] = {
            "count": len(subset),
            "source_cpk_hash_matches_manifest": sum(r["source_cpk_hash_matches_manifest"] for r in subset),
            "source_ranges_in_bounds": sum(r["source_range_in_bounds"] for r in subset),
            "raw_entry_hash_matches_manifest": sum(r["raw_entry_hash_matches_manifest"] for r in subset),
            "raw_entry_equals_extracted": sum(r["raw_entry_equals_extracted"] for r in subset),
        }
    unique_cpks = {}
    for row in results:
        unique_cpks[row["source_cpk"]] = row["source_cpk_hash_matches_manifest"]
    checks = ("source_cpk_hash_matches_manifest", "source_range_in_bounds",
              "raw_entry_hash_matches_manifest", "raw_entry_equals_extracted")
    return {
        "archive": str(archive), "target_entry_count": len(results),
        "unique_source_cpk_count": len(unique_cpks),
        "unique_source_cpk_hashes_match": sum(unique_cpks.values()),
        "family_summaries": family_summary,
        "all_checks_pass": bool(results) and len(unique_cpks) > 0 and all(all(r[k] for k in checks) for r in results),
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
