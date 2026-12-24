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
CPK_DIRECTORY_REQUIRED_COLUMNS = frozenset({
    "FileName", "FileOffset", "FileSize", "ExtractSize",
})


class CpkError(ValueError):
    def __init__(self, message: str, diagnostic: dict | None = None):
        super().__init__(message)
        self.diagnostic = diagnostic or {}

CPK_TOC_INFO_EX_COLUMN_SCHEMA = (
    ("DirName", 0x5A),
    ("FileName", 0x5A),
    ("FileSize", 0x54),
    ("ExtractSize", 0x54),
    ("FileOffset", 0x56),
    ("ID", 0x54),
    ("UserString", 0x3A),
    ("CRC", 0x54),
)


def _recover_cpk_toc_info_ex(packet: bytes, expected_row_count: int | None = None):
    """Recover the known CpkTocInfoEx descriptor layout when its descriptor bytes are obfuscated.

    The recovery is deliberately narrow: it requires the exact UTF table name,
    8 columns, 32-byte rows, the observed 44-byte descriptor region, contiguous
    canonical column-name strings, and (when available) the CpkHeader Files
    count. Original descriptor bytes and the preserved UserString constant are
    retained in the report. No row values or file paths are fabricated.
    """
    probe = probe_utf_layout(packet, 0)
    if not probe.get("valid_magic") or probe.get("table_name_probe") != "CpkTocInfoEx":
        return None

    try:
        size, rows_relative, strings_relative, data_relative = struct.unpack_from(">IIII", packet, 4)
        table_name_relative, column_count, row_length, row_count = struct.unpack_from(">IHHI", packet, 20)
    except struct.error:
        return None

    table_end = 8 + size
    rows_start = 8 + rows_relative
    strings_start = 8 + strings_relative
    data_start = 8 + data_relative
    if (
        table_end > len(packet)
        or size < 24
        or column_count != len(CPK_TOC_INFO_EX_COLUMN_SCHEMA)
        or row_length != 32
        or row_count <= 0
        or (expected_row_count is not None and row_count != expected_row_count)
        or rows_start != 76
        or rows_start + row_count * row_length > strings_start
        or strings_start >= data_start
        or data_start > table_end
        or rows_start - 32 != 44
    ):
        return None

    table_name_start = strings_start + table_name_relative
    if packet.find(b"CpkTocInfoEx\x00", table_name_start, table_end) != table_name_start:
        return None

    # CPK variants do not keep the column-name strings in descriptor order:
    # observed tables include both DirName/FileName and FileName/DirName.
    # Recover each exact, NUL-terminated canonical token independently and
    # reject ambiguous duplicates instead of assuming string-table ordering.
    name_offsets = {}
    for column_name, _flags in CPK_TOC_INFO_EX_COLUMN_SCHEMA:
        encoded = column_name.encode("ascii") + b"\x00"
        matches = []
        cursor = strings_start
        while True:
            found = packet.find(encoded, cursor, data_start)
            if found < 0:
                break
            matches.append(found)
            cursor = found + 1
            if len(matches) > 1:
                return None
        if len(matches) != 1:
            return None
        name_offsets[column_name] = matches[0] - strings_start
    if len(set(name_offsets.values())) != len(name_offsets):
        return None

    # UserString is a constant UTF string column. Keep its original 4-byte
    # constant reference instead of assuming or inventing a value.
    user_string_constant = packet[67:71]
    if len(user_string_constant) != 4:
        return None
    constant_relative = struct.unpack(">I", user_string_constant)[0]
    if strings_start + constant_relative >= data_start:
        return None
    if packet.find(b"\x00", strings_start + constant_relative, data_start) < 0:
        return None

    original_descriptors = packet[32:76]
    rebuilt_descriptors = bytearray()
    for column_name, flags in CPK_TOC_INFO_EX_COLUMN_SCHEMA[:6]:
        rebuilt_descriptors.append(flags)
        rebuilt_descriptors.extend(struct.pack(">I", name_offsets[column_name]))
    rebuilt_descriptors.append(CPK_TOC_INFO_EX_COLUMN_SCHEMA[6][1])
    rebuilt_descriptors.extend(struct.pack(">I", name_offsets["UserString"]))
    rebuilt_descriptors.extend(user_string_constant)
    rebuilt_descriptors.append(CPK_TOC_INFO_EX_COLUMN_SCHEMA[7][1])
    rebuilt_descriptors.extend(struct.pack(">I", name_offsets["CRC"]))
    if len(rebuilt_descriptors) != 44:
        return None
    if bytes(rebuilt_descriptors) == original_descriptors:
        return None

    repaired = bytearray(packet)
    repaired[32:76] = rebuilt_descriptors
    parsed = parse_utf(bytes(repaired), 0)
    expected_names = [name for name, _flags in CPK_TOC_INFO_EX_COLUMN_SCHEMA]
    actual_names = [column.get("name") for column in parsed.get("columns", [])] if parsed else []
    actual_flags = [column.get("flags") for column in parsed.get("columns", [])] if parsed else []
    if parsed is None or actual_names != expected_names:
        return None
    if actual_flags != [flags for _name, flags in CPK_TOC_INFO_EX_COLUMN_SCHEMA]:
        return None
    if len(parsed.get("rows", [])) != row_count:
        return None

    parsed["_schema_recovery"] = {
        "method": "canonical_cpktocinfoex_descriptor_rebuild_v1",
        "table_name": "CpkTocInfoEx",
        "row_count": row_count,
        "row_length": row_length,
        "column_names": expected_names,
        "original_descriptor_hex": original_descriptors.hex(),
        "rebuilt_descriptor_hex": bytes(rebuilt_descriptors).hex(),
        "preserved_user_string_constant_hex": user_string_constant.hex(),
    }
    return parsed


def read_utf_packet(
    read_at,
    offset: int,
    expected_tag: bytes,
    file_size: int,
    declared_payload_size: int | None = None,
    expected_row_count: int | None = None,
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
    layout_probe = probe_utf_layout(packet, 0)
    if expected_tag == b"TOC " and layout_probe.get("table_name_probe") == "CpkTocInfoEx":
        recovered = _recover_cpk_toc_info_ex(packet, expected_row_count)
        if recovered is not None:
            parsed = recovered
    if parsed is None:
        diagnostic = layout_probe
        diagnostic["decrypted_payload_prefix_hex"] = packet[:min(512, len(packet))].hex()
        diagnostic["payload_length"] = len(packet)
        raise CpkError(
            f"invalid CRI UTF table in packet {expected_tag!r}",
            diagnostic=diagnostic,
        )
    parsed["_packet_tag_verified"] = tag_verified
    parsed["_utf_layout_probe"] = layout_probe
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


def cpk_directory_table_diagnostic(table: dict) -> dict[str, object]:
    """Validate the minimum filename-directory schema without guessing column meanings."""
    table_name = str(table.get("table_name", ""))
    columns = table.get("columns", [])
    column_names = {
        str(column.get("name", ""))
        for column in columns
        if isinstance(column, dict) and column.get("name")
    }
    required = set(CPK_DIRECTORY_REQUIRED_COLUMNS)
    missing = sorted(required - column_names)
    rows = table.get("rows", [])
    filename_rows = sum(
        isinstance(row, dict) and isinstance(row.get("FileName"), str) and bool(row["FileName"])
        for row in rows
    ) if isinstance(rows, list) else 0
    is_toc = "toc" in table_name.casefold()
    usable = is_toc and not missing and filename_rows > 0
    return {
        "table_name": table_name,
        "row_count": len(rows) if isinstance(rows, list) else 0,
        "column_names": sorted(column_names),
        "missing_required_columns": missing,
        "nonempty_filename_rows": filename_rows,
        "usable_directory_table": usable,
    }


def has_usable_cpk_directory(report: dict[str, object]) -> bool:
    validation = report.get("directory_table_validation")
    if not isinstance(validation, dict):
        return False
    return int(validation.get("usable_table_count", 0)) > 0 and int(
        report.get("directory_entry_count", 0)
    ) > 0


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
                expected_row_count=values.get("Files") if label == "TOC_HDR" and isinstance(values.get("Files"), int) else None,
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
        packet_summary = {
            "kind": label,
            "offset": offset,
            "packet_bytes": packet_size + 16,
            "table_name": table["table_name"],
            "row_count": len(table["rows"]),
            "packet_tag_verified": table.get("_packet_tag_verified", True),
        }
        if table.get("_schema_recovery"):
            packet_summary["schema_recovery"] = table["_schema_recovery"]
        packets.append(packet_summary)

    toc_tables = [
        table for table in tables
        if "toc" in str(table.get("table_name", "")).casefold()
    ]
    directory_table_diagnostics = [
        cpk_directory_table_diagnostic(table) for table in toc_tables
    ]
    valid_directory_tables = [
        table for table, diagnostic in zip(toc_tables, directory_table_diagnostics)
        if diagnostic["usable_directory_table"]
    ]

    entries = []
    ext_counts: dict[str, int] = {}
    category_counts: dict[str, int] = {}
    candidates = []
    database_candidates = []
    for table in valid_directory_tables:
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
                "crc": row.get("CRC"),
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
                **({"schema_recovery": table["_schema_recovery"]} if table.get("_schema_recovery") else {}),
            }
            for table in tables
        ],
        "directory_entry_count": len(entries),
        "directory_table_validation": {
            "required_columns": sorted(CPK_DIRECTORY_REQUIRED_COLUMNS),
            "toc_table_count": len(toc_tables),
            "usable_table_count": len(valid_directory_tables),
            "tables": directory_table_diagnostics,
            "unresolved_toc_packets": [
                {
                    "kind": packet.get("kind"),
                    "offset": packet.get("offset"),
                    "status": packet.get("status"),
                    "error": packet.get("error"),
                    "utf_diagnostic": packet.get("utf_diagnostic"),
                }
                for packet in packets
                if packet.get("kind") == "TOC_HDR" and packet.get("status") == "unresolved"
            ],
        },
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
    report["status"] = "parsed" if has_usable_cpk_directory(report) else "partial"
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
