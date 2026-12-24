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
    from .cpk_utf_inventory import decrypt_utf, parse_utf, probe_utf_layout
    from .cpk_audio_candidate_inventory import classify as classify_audio_path
except ImportError:
    # Script execution from tools/pes_model has no package context.
    from cpk_utf_inventory import decrypt_utf, parse_utf, probe_utf_layout
    from cpk_audio_candidate_inventory import classify as classify_audio_path


MAX_PACKET = 256 * 1024 * 1024
PACKETS = (
    ("TocOffset", b"TOC ", "TOC_HDR"),
    ("EtocOffset", b"ETOC", "ETOC_HDR"),
    ("ItocOffset", b"ITOC", "ITOC_HDR"),
    ("GtocOffset", b"GTOC", "GTOC_HDR"),
)


class CpkError(ValueError):
    def __init__(self, message: str, diagnostic: dict | None = None):
        super().__init__(message)
        self.diagnostic = diagnostic or {}


def read_utf_packet(
    read_at,
    offset: int,
    expected_tag: bytes,
    file_size: int,
    declared_payload_size: int | None = None,
):
    head = read_at(offset, 16)
    tag_verified = head[:4] == expected_tag
    if tag_verified:
        length = struct.unpack_from("<Q", head, 8)[0]
    else:
        # Some game CPK variants encrypt or replace the 16-byte packet
        # envelope. The CpkHeader size field still bounds the UTF payload.
        length = declared_payload_size if isinstance(declared_payload_size, int) else 0
        if length <= 0:
            raise CpkError(
                f"expected packet {expected_tag!r} at {offset}, got {head[:4]!r}; "
                "no valid declared packet size for bounded fallback"
            )
    if length <= 0 or length > MAX_PACKET:
        raise CpkError(f"packet length {length} outside 1..{MAX_PACKET}")
    if offset + 16 + length > file_size:
        raise CpkError(f"packet {expected_tag!r} exceeds CPK size")
    packet = read_at(offset + 16, length)
    if packet[:4] != b"@UTF":
        packet = decrypt_utf(packet)
    if packet[:4] != b"@UTF":
        raise CpkError(
            f"packet {expected_tag!r} payload is not CRI UTF "
            f"(head={head.hex()}, payload={packet[:8].hex()})"
        )
    parsed = parse_utf(packet, 0)
    if parsed is None:
        diagnostic = probe_utf_layout(packet, 0)
        diagnostic["decrypted_payload_prefix_hex"] = packet[:min(512, len(packet))].hex()
        diagnostic["payload_length"] = len(packet)
        raise CpkError(
            f"invalid CRI UTF table in packet {expected_tag!r}",
            diagnostic=diagnostic,
        )
    parsed["_packet_tag_verified"] = tag_verified
    parsed["_utf_layout_probe"] = probe_utf_layout(packet, 0)
    return parsed, length


DATABASE_FILE_NAMES = {
    "player.bin", "coach.bin", "playerassignment.bin", "team.bin",
    "competition.bin", "competitionentry.bin", "competitionregulation.bin",
    "stadium.bin", "tactics.bin", "tacticsformation.bin",
    "playerappearance.bin", "refereeappearance.bin",
}


def is_player_database_path(path_text: str) -> bool:
    lower = path_text.replace("\\", "/").lower().strip("/")
    basename = PurePosixPath(lower).name
    return basename in DATABASE_FILE_NAMES or "/pesdb/" in f"/{lower}/"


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
        if not isinstance(offset, int) or offset <= 0 or offset in (0xFFFFFFFF, 0xFFFFFFFFFFFFFFFF):
            continue
        if offset + 16 > file_size:
            continue
        size_key = key.replace("Offset", "Size")
        declared_size = values.get(size_key)
        try:
            table, packet_size = read_utf_packet(
                read_at, offset, tag, file_size,
                declared_payload_size=declared_size if isinstance(declared_size, int) else None,
            )
        except CpkError as exc:
            packet_probe = read_at(offset, min(24, file_size - offset)).hex()
            packet_diagnostic = {
                "kind": label,
                "offset": offset,
                "status": "unresolved",
                "packet_probe_hex": packet_probe,
                "error": str(exc),
            }
            if exc.diagnostic:
                packet_diagnostic["utf_diagnostic"] = exc.diagnostic
            packets.append(packet_diagnostic)
            continue
        tables.append(table)
        packets.append({
            "kind": label,
            "offset": offset,
            "packet_bytes": packet_size + 16,
            "table_name": table["table_name"],
            "row_count": len(table["rows"]),
            "packet_tag_verified": table.get("_packet_tag_verified", True),
        })

    entries = []
    ext_counts: dict[str, int] = {}
    category_counts: dict[str, int] = {}
    candidates = []
    database_candidates = []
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
            if is_player_database_path(path_text):
                database_candidates.append(entry)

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
                "column_descriptors": table.get("column_descriptors", []),
                "utf_layout_probe": table.get("_utf_layout_probe", {}),
            }
            for table in tables
        ],
        "directory_entry_count": len(entries),
        "extension_counts": dict(sorted(ext_counts.items())),
        "path_category_counts": dict(sorted(category_counts.items())),
        "audio_path_candidate_count": len(candidates),
        "audio_path_candidates": candidates[:500],
        "database_path_candidate_count": len(database_candidates),
        "database_path_candidates": database_candidates[:2000],
        "directory_entries": entries,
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
    report["status"] = "parsed" if any(p["kind"] == "TOC_HDR" and p.get("table_name") for p in report["packets"]) else "partial"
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
