#!/usr/bin/env python3
"""Extract bounded, path-matched raw CPK entries after size/hash and offset checks."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path, PurePosixPath


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(4 * 1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def safe_relative_path(value: str) -> Path:
    normalized = value.replace("\\", "/")
    posix = PurePosixPath(normalized)
    if posix.is_absolute() or any(part in ("", ".", "..") for part in posix.parts):
        raise ValueError("unsafe archive path")
    if not posix.parts:
        raise ValueError("empty archive path")
    return Path(*posix.parts)


def parse_extensions(value: str) -> set[str]:
    result = set()
    for item in value.split(","):
        item = item.strip().lower()
        if not item:
            continue
        if not item.startswith("."):
            item = "." + item
        result.add(item)
    if not result:
        raise ValueError("at least one extension is required")
    return result


def run(args: argparse.Namespace) -> dict:
    report = json.loads(args.report.read_text(encoding="utf-8"))
    expected_size = report.get("size_bytes")
    expected_sha = report.get("sha256")
    if not isinstance(expected_size, int) or expected_size != args.cpk.stat().st_size:
        raise SystemExit("CPK size does not match inventory report; refusing extraction")
    actual_sha = sha256_file(args.cpk)
    if not isinstance(expected_sha, str) or actual_sha.lower() != expected_sha.lower():
        raise SystemExit("CPK SHA-256 does not match inventory report; refusing extraction")

    header = report.get("header_values") or {}
    content_offset = header.get("ContentOffset")
    toc_offset = header.get("TocOffset")
    if not isinstance(content_offset, int) or not isinstance(toc_offset, int):
        raise SystemExit("Missing validated integer CPK ContentOffset/TocOffset; refusing extraction")
    if content_offset < 0 or toc_offset < 0:
        raise SystemExit("Negative CPK offset; refusing extraction")
    base = min(content_offset, toc_offset)

    try:
        extensions = parse_extensions(args.extensions)
        matcher = re.compile(args.match_regex, re.IGNORECASE)
    except (ValueError, re.error) as exc:
        raise SystemExit(f"Invalid selection rule: {exc}") from exc

    max_file = args.max_size_mb * 1024 * 1024
    total_limit = args.max_total_mb * 1024 * 1024
    if min(max_file, total_limit, args.max_files) <= 0:
        raise SystemExit("Extraction limits must be positive")

    args.output.mkdir(parents=True, exist_ok=True)
    candidate_root = args.output / args.cpk.stem
    candidate_root.mkdir(parents=True, exist_ok=True)
    rows = []
    extracted_total = 0
    extracted_count = 0
    candidates = 0

    with args.cpk.open("rb") as source:
        for entry in report.get("directory_entries", []):
            raw_path = str(entry.get("path", ""))
            suffix = PurePosixPath(raw_path.replace("\\", "/")).suffix.lower()
            if suffix not in extensions or not matcher.search(raw_path):
                continue
            candidates += 1
            row = {
                "path": raw_path,
                "extension": suffix,
                "stored_size": entry.get("file_size"),
                "extract_size": entry.get("extract_size"),
                "relative_offset": entry.get("file_offset"),
                "status": "pending",
            }

            if extracted_count >= args.max_files:
                row["status"] = "file_count_limit"
                rows.append(row)
                continue

            stored = row["stored_size"]
            unpacked = row["extract_size"]
            relative = row["relative_offset"]
            if not all(isinstance(v, int) and v >= 0 for v in (stored, unpacked, relative)):
                row["status"] = "invalid_directory_metadata"
                rows.append(row)
                continue
            if stored <= 0:
                row["status"] = "empty_entry"
                rows.append(row)
                continue
            if stored != unpacked:
                row["status"] = "compressed_entry_not_decoded"
                rows.append(row)
                continue
            if stored > max_file:
                row["status"] = "per_file_size_limit"
                rows.append(row)
                continue
            if extracted_total + stored > total_limit:
                row["status"] = "total_size_limit"
                rows.append(row)
                continue

            absolute = base + relative
            if absolute < base or absolute + stored > args.cpk.stat().st_size:
                row["status"] = "out_of_bounds"
                rows.append(row)
                continue
            try:
                relpath = safe_relative_path(raw_path)
            except ValueError:
                row["status"] = "unsafe_archive_path"
                rows.append(row)
                continue

            source.seek(absolute)
            payload = source.read(stored)
            if len(payload) != stored:
                row["status"] = "short_read"
                rows.append(row)
                continue

            destination = args.output / args.cpk.stem / relpath
            destination.parent.mkdir(parents=True, exist_ok=True)
            destination.write_bytes(payload)
            row.update({
                "status": "extracted_raw",
                "absolute_offset": absolute,
                "sha256": hashlib.sha256(payload).hexdigest(),
                "output": str(destination),
            })
            extracted_total += stored
            extracted_count += 1
            rows.append(row)

    result = {
        "source_cpk": args.cpk.name,
        "source_size_bytes": expected_size,
        "source_sha256": actual_sha,
        "content_base": base,
        "candidate_count": candidates,
        "extracted_count": extracted_count,
        "extracted_bytes": extracted_total,
        "limits": {
            "max_file_bytes": max_file,
            "max_total_bytes": total_limit,
            "max_files": args.max_files,
            "extensions": sorted(extensions),
            "match_regex": args.match_regex,
        },
        "entries": rows,
        "limitations": [
            "Only entries with equal stored and extract sizes are copied raw.",
            "Compressed CRILAYLA/WESYS entries are recorded, not silently decoded here.",
            "A path match does not prove model semantics; extracted payloads remain audit candidates."
        ],
    }
    (args.output / (args.cpk.stem + "-path-extraction-manifest.json")).write_text(
        json.dumps(result, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cpk", type=Path)
    parser.add_argument("report", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--match-regex", required=True)
    parser.add_argument("--extensions", default=".fmdl,.model,.mtl,.dds,.ftex,.skl,.xml,.db,.irv,.lmn,.bin")
    parser.add_argument("--max-size-mb", type=int, default=32)
    parser.add_argument("--max-total-mb", type=int, default=256)
    parser.add_argument("--max-files", type=int, default=1500)
    args = parser.parse_args()
    result = run(args)
    print(json.dumps({
        "source_cpk": result["source_cpk"],
        "candidates": result["candidate_count"],
        "extracted": result["extracted_count"],
        "bytes": result["extracted_bytes"],
        "manifest": str(args.output / (args.cpk.stem + "-path-extraction-manifest.json")),
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
