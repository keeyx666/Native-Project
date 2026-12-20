#!/usr/bin/env python3
"""Read-only offset-aware WESYS segment audit for FACE texture companions."""
from __future__ import annotations
import argparse, hashlib, json, zipfile, zlib
from pathlib import Path

MAGIC = b"WESYS"
CHUNK = 64 * 1024


def scan_segments(raw: bytes) -> dict:
    positions, cursor = [], 0
    while True:
        pos = raw.find(MAGIC, cursor)
        if pos < 0:
            break
        positions.append(pos)
        cursor = pos + 1
    segments = []
    for marker in positions:
        start = marker - 3
        if start < 0 or start + 16 > len(raw):
            segments.append({"marker_offset": marker, "status": "invalid_wrapper_prefix"})
            continue
        compressed_size = int.from_bytes(raw[start + 8:start + 12], "big")
        expected_size = int.from_bytes(raw[start + 12:start + 16], "big")
        payload_start = start + 16
        available = max(0, min(compressed_size, len(raw) - payload_start))
        payload = raw[payload_start:payload_start + available]
        dec = zlib.decompressobj()
        emitted = 0
        error = None
        first_bytes = bytearray()
        for offset in range(0, len(payload), CHUNK):
            try:
                piece = dec.decompress(payload[offset:offset + CHUNK])
                emitted += len(piece)
                if len(first_bytes) < 32:
                    first_bytes.extend(piece[:32-len(first_bytes)])
            except zlib.error as exc:
                error = str(exc)
                break
        if error:
            status = "zlib_error"
        elif dec.eof and available == compressed_size and emitted == expected_size and not dec.unused_data and not dec.unconsumed_tail:
            status = "strict_complete"
        else:
            status = "incomplete_stream"
        segments.append({
            "marker_offset": marker, "wrapper_start": start,
            "declared_compressed_bytes": compressed_size,
            "declared_decoded_bytes": expected_size,
            "available_compressed_bytes": available,
            "missing_compressed_bytes": max(0, compressed_size - available),
            "emitted_decoded_prefix_bytes": emitted,
            "zlib_eof": dec.eof, "status": status,
            "decoded_prefix_magic": bytes(first_bytes[:4]).decode("ascii", "replace"),
            "zlib_error": error,
        })
    return {"file_bytes": len(raw), "sha256": hashlib.sha256(raw).hexdigest(),
            "wesys_marker_offsets": positions, "segments": segments,
            "classification": "no_wesys_marker_found" if not positions else "wesys_segment_candidates_found"}


def audit_archive(path: Path) -> dict:
    rows, errors = [], []
    with zipfile.ZipFile(path) as archive:
        bad_entry = archive.testzip()
        for name in sorted(archive.namelist()):
            if "/face/real/" not in name or not (name.endswith("/eye_occlusion.dds") or name.endswith("/face_normal.dds")):
                continue
            try:
                result = scan_segments(archive.read(name))
                result["path"] = name
                result["basename"] = name.rsplit("/", 1)[-1]
                rows.append(result)
            except Exception as exc:
                errors.append({"path": name, "error": str(exc)})
    counts = {}
    for basename in ("eye_occlusion.dds", "face_normal.dds"):
        group = [x for x in rows if x["basename"] == basename]
        status_counts, offset_counts = {}, {}
        for item in group:
            status = ("no_wesys_marker_found" if not item["segments"] else
                      "+".join(sorted({s["status"] for s in item["segments"]})))
            status_counts[status] = status_counts.get(status, 0) + 1
            for offset in item["wesys_marker_offsets"]:
                key = str(offset - 3)
                offset_counts[key] = offset_counts.get(key, 0) + 1
        counts[basename] = {"file_count": len(group), "status_counts": status_counts,
                            "wrapper_start_offset_counts": offset_counts}
    return {"format": "keeyx-face-texture-offset-aware-segment-audit-v1",
            "archive": str(path), "archive_testzip_bad_entry": bad_entry,
            "audited_file_count": len(rows), "error_count": len(errors),
            "summary": counts, "files": rows, "errors": errors,
            "interpretation": "A missing WESYS marker does not prove encryption or corruption. A WESYS segment is complete only when compressed bytes, zlib EOF, decoded size, and trailing-data checks all pass."}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("archive", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = audit_archive(args.archive)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"audited_file_count": report["audited_file_count"],
                      "error_count": report["error_count"],
                      "archive_testzip_bad_entry": report["archive_testzip_bad_entry"],
                      "summary": report["summary"]}, indent=2))
    return 0 if not report["errors"] and report["archive_testzip_bad_entry"] is None else 1


if __name__ == "__main__":
    raise SystemExit(main())
