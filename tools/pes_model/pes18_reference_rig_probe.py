#!/usr/bin/env python3
"""Bounded structural probe for the technical-only FMDL/SKL reference ZIP.

This archive is a format reference, not a PES18 production asset pack. The probe
reports mesh descriptors and skeleton string/header evidence only; it never
copies the reference files into Android production assets.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import tempfile
import zipfile
from collections import Counter
from pathlib import Path, PurePosixPath

try:
    # Direct CLI execution puts tools/pes_model on sys.path.
    from fmdl_mesh_inventory import inspect as inspect_fmdl
except ModuleNotFoundError:
    # Unit tests import this module from the repository root.
    from tools.pes_model.fmdl_mesh_inventory import inspect as inspect_fmdl

MAX_ENTRIES = 2_000
MAX_SINGLE_BYTES = 2 * 1024 * 1024
MAX_TOTAL_BYTES = 32 * 1024 * 1024
MAX_STRINGS = 80


def _safe_member_name(name: str) -> PurePosixPath:
    if not name or "\\x00" in name or "\\\\" in name:
        raise ValueError(f"unsafe reference ZIP member path: {name!r}")
    raw_parts = name.split("/")
    if any(part in ("", ".", "..") for part in raw_parts):
        raise ValueError(f"unsafe reference ZIP member path: {name!r}")
    path = PurePosixPath(name)
    if path.is_absolute():
        raise ValueError(f"unsafe reference ZIP member path: {name!r}")
    return path


def _printable_ascii(data: bytes) -> list[str]:
    found = []
    for match in re.finditer(rb"[\x20-\x7e]{4,}", data):
        value = match.group(0).decode("ascii", "replace").strip()
        if value and value not in found:
            found.append(value)
        if len(found) >= MAX_STRINGS:
            break
    return found


def _printable_utf16le(data: bytes) -> list[str]:
    found = []
    for start in (0, 1):
        usable = data[start:]
        usable = usable[:len(usable) - (len(usable) % 2)]
        if not usable:
            continue
        text = usable.decode("utf-16le", "ignore")
        for value in re.findall(r"[\x20-\x7e]{4,}", text):
            value = value.strip()
            if value and value not in found:
                found.append(value)
            if len(found) >= MAX_STRINGS:
                return found
    return found


def inspect_skeleton(name: str, data: bytes) -> dict:
    return {
        "file": name,
        "size_bytes": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
        "header_hex_128": data[:128].hex(),
        "ascii_strings": _printable_ascii(data),
        "utf16le_strings": _printable_utf16le(data),
        "interpretation": "raw header/string evidence only; bone hierarchy semantics are not inferred",
    }


def probe_reference_zip(
    archive: Path,
    *,
    max_single_bytes: int = MAX_SINGLE_BYTES,
    max_total_bytes: int = MAX_TOTAL_BYTES,
) -> dict:
    if not archive.is_file():
        raise FileNotFoundError(archive)
    if max_single_bytes <= 0 or max_total_bytes <= 0:
        raise ValueError("extraction limits must be positive")

    with zipfile.ZipFile(archive) as zf:
        infos = [info for info in zf.infolist() if not info.is_dir()]
        if len(infos) > MAX_ENTRIES:
            raise ValueError(f"reference ZIP has too many entries: {len(infos)}")
        seen = set()
        candidates = []
        total = 0
        for info in infos:
            relative = _safe_member_name(info.filename)
            normalized = relative.as_posix()
            if normalized in seen:
                raise ValueError(f"duplicate reference ZIP member: {normalized}")
            seen.add(normalized)
            suffix = relative.suffix.casefold()
            if suffix not in (".fmdl", ".skl"):
                continue
            if info.file_size < 1 or info.file_size > max_single_bytes:
                raise ValueError(
                    f"reference asset size is outside limits: {normalized} ({info.file_size})"
                )
            total += info.file_size
            if total > max_total_bytes:
                raise ValueError(f"reference asset budget exceeded: {total} bytes")
            candidates.append((info, relative))

        bad = zf.testzip()
        if bad is not None:
            raise ValueError(f"reference ZIP CRC failure: {bad}")

        fmdl_rows = []
        skeleton_rows = []
        errors = []
        vertex_formats = Counter()
        mesh_total = 0
        vertex_total = 0

        with tempfile.TemporaryDirectory(prefix="keeyx-fmdl-reference-") as temp:
            root = Path(temp)
            for info, relative in candidates:
                payload = zf.read(info)
                if len(payload) != info.file_size:
                    errors.append({
                        "file": relative.as_posix(),
                        "error": "decompressed size did not match ZIP directory",
                    })
                    continue
                destination = root / relative
                destination.parent.mkdir(parents=True, exist_ok=True)
                destination.write_bytes(payload)

                if relative.suffix.casefold() == ".skl":
                    skeleton_rows.append(inspect_skeleton(relative.as_posix(), payload))
                    continue

                try:
                    row = inspect_fmdl(destination, root)
                    fmdl_rows.append(row)
                    mesh_total += int(row.get("mesh_count", 0))
                    for mesh in row.get("meshes", []):
                        vertex_total += int(mesh.get("vertex_count", 0))
                        vertex_formats[str(mesh.get("vertex_format_id"))] += 1
                except Exception as exc:
                    errors.append({
                        "file": relative.as_posix(),
                        "error": str(exc)[:500],
                        "sha256": hashlib.sha256(payload).hexdigest(),
                        "size_bytes": len(payload),
                    })

    return {
        "source_archive": archive.name,
        "archive_role": "technical-reference-only; not a PES18 production asset",
        "production_asset_copy_performed": False,
        "zip_crc": "verified",
        "entry_count": len(infos),
        "candidate_count": len(candidates),
        "candidate_uncompressed_bytes": total,
        "probe_status": "complete" if not errors else "partial",
        "fmdl_total": sum(1 for _, path in candidates if path.suffix.casefold() == ".fmdl"),
        "fmdl_parsed": len(fmdl_rows),
        "skeleton_total": len(skeleton_rows),
        "mesh_total": mesh_total,
        "vertex_count_sum_from_mesh_records": vertex_total,
        "vertex_format_id_counts": dict(sorted(vertex_formats.items())),
        "fmdl": fmdl_rows,
        "skeletons": skeleton_rows,
        "errors": errors,
        "limitations": [
            "FMDL mesh records are descriptor-level only; vertex/index buffers and material semantics are not decoded.",
            "SKL files are reported as bounded headers and printable-string evidence only; hierarchy, local transforms, inverse binds and scale conventions are not inferred.",
            "A technical reference structure does not establish compatibility with PES18 model files or authorize production asset reuse.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--max-single-mb", type=int, default=2)
    parser.add_argument("--max-total-mb", type=int, default=32)
    args = parser.parse_args()

    report = probe_reference_zip(
        args.archive,
        max_single_bytes=args.max_single_mb * 1024 * 1024,
        max_total_bytes=args.max_total_mb * 1024 * 1024,
    )
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        key: report[key] for key in (
            "archive_role", "zip_crc", "entry_count", "candidate_count",
            "fmdl_total", "fmdl_parsed", "skeleton_total", "mesh_total",
            "vertex_count_sum_from_mesh_records", "errors",
        )
    }, ensure_ascii=False))
    # Parser gaps remain visible in the report but do not invalidate the ZIP or block independent audits.
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
