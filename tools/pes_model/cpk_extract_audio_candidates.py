#!/usr/bin/env python3
"""Extract bounded, uncompressed audio candidates from a parsed PES2018 CPK."""
from __future__ import annotations
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath

KNOWN_SIGNATURES = (
    (b"HCA\\x00", "cri_hca"),
    (b"AFS2", "cri_afs2_awb"),
    (b"RIFF", "riff_container"),
    (b"OggS", "ogg"),
    (b"fLaC", "flac"),
    (b"ID3", "mp3_id3"),
    (b"@UTF", "cri_utf_container"),
)

def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(4 * 1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()

def signature(payload: bytes) -> str:
    for magic, label in KNOWN_SIGNATURES:
        if payload.startswith(magic):
            return label
    return "unknown_binary_signature"

def safe_relative_path(value: str) -> Path:
    parts = [part for part in PurePosixPath(value.replace("\\", "/")).parts
             if part not in ("", ".", "/", "..")]
    if not parts:
        raise ValueError("empty or unsafe archive path")
    return Path(*parts)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cpk", type=Path)
    ap.add_argument("candidate_report", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    ap.add_argument("--max-size-mb", type=int, default=128)
    ap.add_argument("--max-total-mb", type=int, default=1024)
    ap.add_argument("--max-files", type=int, default=4000)
    args = ap.parse_args()

    report = json.loads(args.candidate_report.read_text(encoding="utf-8"))
    expected_size = report.get("size_bytes")
    expected_sha = report.get("sha256")
    actual_size = args.cpk.stat().st_size
    if not isinstance(expected_size, int) or actual_size != expected_size:
        raise SystemExit("CPK size does not match the inventory; refusing extraction")
    actual_sha = sha256_file(args.cpk)
    if not isinstance(expected_sha, str) or actual_sha.lower() != expected_sha.lower():
        raise SystemExit("CPK SHA-256 does not match the inventory; refusing extraction")

    header = report.get("header_values") or {}
    content = header.get("ContentOffset")
    toc = header.get("TocOffset")
    if not isinstance(content, int) or not isinstance(toc, int):
        raise SystemExit("Missing validated CPK offsets; refusing extraction")
    base = min(content, toc)

    max_file = args.max_size_mb * 1024 * 1024
    total_limit = args.max_total_mb * 1024 * 1024
    args.output.mkdir(parents=True, exist_ok=True)
    results = []
    extracted_total = 0
    extracted_count = 0

    with args.cpk.open("rb") as source:
        for entry in report.get("candidates", []):
            path_text = str(entry.get("path", ""))
            row = {
                "path": path_text,
                "categories": entry.get("categories", []),
                "file_size": entry.get("file_size"),
                "extract_size": entry.get("extract_size"),
                "file_offset": entry.get("file_offset"),
            }
            if extracted_count >= args.max_files:
                row["status"] = "file_count_limit"
                results.append(row)
                continue
            stored, unpacked, relative = row["file_size"], row["extract_size"], row["file_offset"]
            if not all(isinstance(value, int) and value >= 0 for value in (stored, unpacked, relative)):
                row["status"] = "invalid_directory_metadata"
                results.append(row)
                continue
            if stored != unpacked:
                row["status"] = "compressed_entry_not_decoded"
                results.append(row)
                continue
            if stored <= 0 or stored > max_file:
                row["status"] = "per_file_size_limit"
                results.append(row)
                continue
            if extracted_total + stored > total_limit:
                row["status"] = "total_size_limit"
                results.append(row)
                continue
            offset = base + relative
            if offset < 0 or offset + stored > actual_size:
                row["status"] = "out_of_bounds"
                results.append(row)
                continue
            try:
                relative_path = safe_relative_path(path_text)
            except ValueError:
                row["status"] = "unsafe_archive_path"
                results.append(row)
                continue
            source.seek(offset)
            payload = source.read(stored)
            if len(payload) != stored:
                row["status"] = "short_read"
                results.append(row)
                continue

            target = args.output / relative_path
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(payload)
            row.update({
                "status": "extracted_raw",
                "absolute_offset": offset,
                "sha256": hashlib.sha256(payload).hexdigest(),
                "signature": signature(payload),
                "first_32_bytes_hex": payload[:32].hex(" "),
                "output": str(target),
            })
            extracted_total += stored
            extracted_count += 1
            results.append(row)

    manifest = {
        "cpk": report.get("cpk"),
        "cpk_sha256": actual_sha,
        "candidate_count": len(results),
        "extracted_count": extracted_count,
        "extracted_bytes": extracted_total,
        "entries": results,
        "limitations": (
            "Only entries with equal stored/extract sizes were copied byte-for-byte. "
            "Compressed CRILAYLA/other entries are recorded but not decoded. Signature labels "
            "are preliminary and do not replace codec validation or audio audition."
        ),
    }
    manifest_path = args.output / "audio-extraction-manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps({
        "cpk": manifest["cpk"],
        "candidates": manifest["candidate_count"],
        "extracted": extracted_count,
        "bytes": extracted_total,
        "manifest": str(manifest_path),
    }))

if __name__ == "__main__":
    main()
