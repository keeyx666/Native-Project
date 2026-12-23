#!/usr/bin/env python3
"""Sparse CRI UTF directory reader for CPK files.

Reads the CPK header and only the packets referenced by that header. It does
not load a multi-gigabyte CPK or decompress its stored payload entries.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path, PurePosixPath
import struct

try:
    from .cpk_utf_inventory import decrypt_utf, parse_utf
    from .cpk_audio_candidate_inventory import classify as classify_audio_path
except ImportError:
    # Script execution from tools/pes_model has no package context.
    from cpk_utf_inventory import decrypt_utf, parse_utf
    from cpk_audio_candidate_inventory import classify as classify_audio_path


MAX_PACKET = 256 * 1024 * 1024
PACKETS = (
    ("TocOffset", b"TOC ", "TOC_HDR"),
    ("EtocOffset", b"ETOC", "ETOC_HDR"),
    ("ItocOffset", b"ITOC", "ITOC_HDR"),
    ("GtocOffset", b"GTOC", "GTOC_HDR"),
)


class CpkError(ValueError):
    pass


def read_utf_packet(read_at, offset: int, expected_tag: bytes, file_size: int):
    head = read_at(offset, 16)
    if head[:4] != expected_tag:
        raise CpkError(f"expected packet {expected_tag!r} at {offset}, got {head[:4]!r}")
    length = struct.unpack_from("<Q", head, 8)[0]
    if length <= 0 or length > MAX_PACKET:
        raise CpkError(f"packet length {length} outside 1..{MAX_PACKET}")
    if offset + 16 + length > file_size:
        raise CpkError(f"packet {expected_tag!r} exceeds CPK size")
    packet = read_at(offset + 16, length)
    if packet[:4] != b"@UTF":
        packet = decrypt_utf(packet)
    if packet[:4] != b"@UTF":
        raise CpkError(f"packet {expected_tag!r} does not contain a CRI UTF table")
    parsed = parse_utf(packet, 0)
    if parsed is None:
        raise CpkError(f"invalid CRI UTF table in packet {expected_tag!r}")
    return parsed, length


def inventory_cpk_reader(read_at, file_size: int, display_name: str) -> dict[str, object]:
    if file_size < 16:
        raise CpkError("CPK is shorter than its packet header")
    header, header_packet_size = read_utf_packet(read_at, 0, b"CPK ", file_size)
    if header["table_name"] != "CpkHeader":
        raise CpkError(f"expected CpkHeader table, got {header['table_name']!r}")
    if not header["rows"]:
        raise CpkError("CpkHeader has no rows")
    values = header["rows"][0]
    packets = [{
        "kind": "CPK_HDR",
        "table_name": header["table_name"],
        "offset": 0,
        "packet_bytes": header_packet_size + 16,
        "row_count": len(header["rows"]),
    }]
    tables = [header]
    for key, tag, label in PACKETS:
        offset = values.get(key)
        if not isinstance(offset, int) or offset < 0 or offset in (0xFFFFFFFF, 0xFFFFFFFFFFFFFFFF):
            continue
        if offset + 16 > file_size:
            continue
        try:
            table, packet_size = read_utf_packet(read_at, offset, tag, file_size)
        except CpkError as exc:
            packets.append({"kind": label, "offset": offset, "status": "invalid", "error": str(exc)})
            continue
        tables.append(table)
        packets.append({
            "kind": label,
            "offset": offset,
            "packet_bytes": packet_size + 16,
            "table_name": table["table_name"],
            "row_count": len(table["rows"]),
        })

    entries = []
    ext_counts: dict[str, int] = {}
    category_counts: dict[str, int] = {}
    candidates = []
    for table in tables:
        if "toc" not in str(table["table_name"]).lower():
            continue
        for row in table["rows"]:
            filename = row.get("FileName", "")
            dirname = row.get("DirName", "")
            if not filename and not dirname:
                continue
            path_text = (str(dirname).strip("/") + "/" if dirname else "") + str(filename)
            suffix = PurePosixPath(path_text).suffix.lower() or "<no-extension>"
            ext_counts[suffix] = ext_counts.get(suffix, 0) + 1
            categories = classify_audio_path(path_text)
            for category in categories:
                category_counts[category] = category_counts.get(category, 0) + 1
            entry = {
                "table": table["table_name"],
                "path": path_text,
                "file_size": row.get("FileSize"),
                "extract_size": row.get("ExtractSize"),
                "file_offset": row.get("FileOffset"),
                "id": row.get("ID"),
            }
            entries.append(entry)
            if categories:
                candidates.append({**entry, "categories": categories})

    return {
        "file": display_name,
        "size_bytes": file_size,
        "header_values": values,
        "packets": packets,
        "tables": [
            {
                "name": table["table_name"],
                "offset": table["offset"],
                "row_count": len(table["rows"]),
                "columns": [column["name"] for column in table["columns"]],
            }
            for table in tables
        ],
        "directory_entry_count": len(entries),
        "extension_counts": dict(sorted(ext_counts.items())),
        "path_category_counts": dict(sorted(category_counts.items())),
        "audio_path_candidate_count": len(candidates),
        "audio_path_candidates": candidates[:500],
        "directory_entry_samples": entries[:500],
        "limitations": [
            "Reads CPK_HDR and referenced CRI UTF directory packets only.",
            "Does not decompress or extract CPK payload files.",
            "Path-based voice/audio labels are search candidates, not semantic audio validation.",
        ],
    }


def inventory_cpk(path: Path) -> dict[str, object]:
    file_size = path.stat().st_size

    def read_at(offset: int, length: int) -> bytes:
        if offset < 0 or length < 0 or offset + length > file_size:
            raise CpkError(f"packet read out of bounds: offset={offset}, length={length}")
        with path.open("rb") as stream:
            stream.seek(offset)
            value = stream.read(length)
        if len(value) != length:
            raise CpkError(f"short CPK read at {offset}: {len(value)}/{length}")
        return value

    return inventory_cpk_reader(read_at, file_size, path.name)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("cpk", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = inventory_cpk(args.cpk)
    except Exception as exc:
        report = {"file": args.cpk.name, "status": "failed", "error": str(exc)}
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2
    report["status"] = "parsed" if any(p["kind"] == "TOC_HDR" and p.get("status") != "invalid" for p in report["packets"]) else "partial"
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "file": report["file"],
        "status": report["status"],
        "directory_entries": report["directory_entry_count"],
        "path_candidates": report["audio_path_candidate_count"],
    }))
    return 0 if report["status"] == "parsed" else 2


if __name__ == "__main__":
    raise SystemExit(main())
