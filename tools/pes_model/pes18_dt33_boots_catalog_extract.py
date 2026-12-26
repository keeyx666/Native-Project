#!/usr/bin/env python3
"""Extract the bounded DT33 PES18 boots source family into a hash-manifested catalogue."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .pes18_playersuit_skin_glb_export import read_entry_payload, sha256_file
except ImportError:
    from pes18_playersuit_skin_glb_export import read_entry_payload, sha256_file

EXPECTED_CPK_BYTES = 43_335_503
EXPECTED_CPK_SHA256 = "9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032"
BOOT_PREFIX = "common/character0/model/character/boots/"
ALLOWED_EXTENSIONS = {".bin", ".dds", ".model", ".mtl", ".xml"}
MAX_ENTRY_BYTES = 16 * 1024 * 1024
MAX_TOTAL_BYTES = 64 * 1024 * 1024


class BootsCatalogError(ValueError):
    """Invalid DT33 source, inventory entry, or extracted boots family."""


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def safe_boot_relative_path(source_path: str) -> str | None:
    if not isinstance(source_path, str) or not source_path.startswith(BOOT_PREFIX):
        return None
    remainder = source_path[len(BOOT_PREFIX):]
    path = PurePosixPath(remainder)
    if not remainder or path.is_absolute() or any(part in ("", ".", "..") for part in remainder.split("/")):
        raise BootsCatalogError(f"unsafe DT33 boots path: {source_path!r}")
    if path.suffix.casefold() not in ALLOWED_EXTENSIONS:
        return None
    return path.as_posix()


def select_boots_entries(entries: list[dict[str, Any]]) -> list[tuple[str, dict[str, Any]]]:
    selected: list[tuple[str, dict[str, Any]]] = []
    seen: set[str] = set()
    for row in entries:
        source_path = row.get("path")
        if not isinstance(source_path, str) or not source_path.startswith(BOOT_PREFIX):
            continue
        relative = safe_boot_relative_path(source_path)
        if relative is None:
            continue
        key = relative.casefold()
        if key in seen:
            raise BootsCatalogError(f"duplicate DT33 boots entry: {relative}")
        seen.add(key)
        selected.append((relative, row))
    selected.sort(key=lambda item: item[0].casefold())
    return selected


def extract_boots_catalog(
    cpk_path: Path,
    inventory_path: Path,
    output_dir: Path,
) -> dict[str, Any]:
    if not cpk_path.is_file() or not inventory_path.is_file():
        raise FileNotFoundError("DT33 CPK and its parsed inventory must exist")
    if cpk_path.stat().st_size != EXPECTED_CPK_BYTES:
        raise BootsCatalogError("DT33 source file size differs from the pinned release")
    source_sha = sha256_file(cpk_path)
    if source_sha != EXPECTED_CPK_SHA256:
        raise BootsCatalogError("DT33 source SHA-256 differs from the pinned release")

    inventory = json.loads(inventory_path.read_text(encoding="utf-8"))
    if inventory.get("size_bytes") not in (None, EXPECTED_CPK_BYTES):
        raise BootsCatalogError("DT33 inventory size differs from the pinned release")
    header = inventory.get("header_values")
    entries = inventory.get("directory_entries")
    if not isinstance(header, dict) or not isinstance(entries, list):
        raise BootsCatalogError("DT33 inventory is missing its parsed directory")
    selected = select_boots_entries(entries)
    if len(selected) != 405:
        raise BootsCatalogError(f"DT33 boots family inventory changed: expected 405 entries, got {len(selected)}")

    output_dir.mkdir(parents=True, exist_ok=True)
    total_bytes = 0
    extension_counts: dict[str, int] = {}
    file_rows: list[dict[str, Any]] = []

    for relative, _entry in selected:
        source_path = BOOT_PREFIX + relative
        decoded, source_meta, stored = read_entry_payload(cpk_path, header, entries, source_path)
        if len(stored) > MAX_ENTRY_BYTES or len(decoded) > MAX_ENTRY_BYTES:
            raise BootsCatalogError(f"entry exceeds per-file extraction limit: {source_path}")
        total_bytes += len(decoded)
        if total_bytes > MAX_TOTAL_BYTES:
            raise BootsCatalogError("DT33 boots extraction exceeded the bounded total size limit")
        target = output_dir / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(decoded)
        extension = target.suffix.casefold()
        extension_counts[extension] = extension_counts.get(extension, 0) + 1
        file_rows.append({
            "source_path": source_path,
            "catalog_path": relative,
            "bytes": len(decoded),
            "sha256": sha256_bytes(decoded),
            "stored_bytes": len(stored),
            "stored_sha256": sha256_bytes(stored),
            "cpk_entry": source_meta,
        })

    manifest = {
        "format": "keeyx-pes18-dt33-boots-source-catalog-v1",
        "source_cpk": {
            "name": cpk_path.name,
            "bytes": cpk_path.stat().st_size,
            "sha256": source_sha,
        },
        "scope": BOOT_PREFIX,
        "entry_count": len(file_rows),
        "decoded_total_bytes": total_bytes,
        "extension_counts": dict(sorted(extension_counts.items())),
        "all_source_payloads_hash_verified": True,
        "files": file_rows,
    }
    manifest_path = output_dir / "dt33-boots-catalog-manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return {
        "status": "DT33_BOOTS_CATALOG_EXTRACTED",
        "entry_count": len(file_rows),
        "decoded_total_bytes": total_bytes,
        "extension_counts": manifest["extension_counts"],
        "manifest": str(manifest_path),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cpk", type=Path, required=True)
    parser.add_argument("--inventory", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    print(json.dumps(extract_boots_catalog(args.cpk, args.inventory, args.output_dir), indent=2))


if __name__ == "__main__":
    main()
