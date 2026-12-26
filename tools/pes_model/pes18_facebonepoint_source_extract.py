#!/usr/bin/env python3
"""Extract one exact, hash-pinned dt32 FACE bone-point payload with strict bounds."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
from typing import Any

try:
    from tools.pes_model.pes18_x360_database_extract import cpk_entry_absolute_range
    from tools.pes_model.crilayla import extract_cpk_payload
except ModuleNotFoundError:
    from pes18_x360_database_extract import cpk_entry_absolute_range
    from crilayla import extract_cpk_payload


PINNED_CPK_SIZE = 267567962
PINNED_CPK_SHA256 = "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b"
TARGET_PATH = "common/character1/model/character/face/montage/facebonepoint.bin"
TARGET_ENTRY_ID = 3741
TARGET_FILE_OFFSET = 225796096
TARGET_STORED_BYTES = 5086
TARGET_DECODED_BYTES = 5086
MAX_SOURCE_READ_BYTES = 64 * 1024


class FaceBonePointExtractError(ValueError):
    pass


def exact_facebonepoint_entry(entries: list[dict[str, Any]]) -> dict[str, Any]:
    if not isinstance(entries, list):
        raise FaceBonePointExtractError("CPK directory_entries must be a list")
    found = [row for row in entries if row.get("path") == TARGET_PATH]
    if len(found) != 1:
        raise FaceBonePointExtractError(
            f"expected one exact facebonepoint entry, found {len(found)}"
        )
    row = found[0]
    expected = {
        "id": TARGET_ENTRY_ID,
        "file_offset": TARGET_FILE_OFFSET,
        "file_size": TARGET_STORED_BYTES,
        "extract_size": TARGET_DECODED_BYTES,
    }
    for field, value in expected.items():
        if row.get(field) != value:
            raise FaceBonePointExtractError(
                f"facebonepoint {field} differs from pinned inventory: {row.get(field)!r}"
            )
    if row["file_size"] > MAX_SOURCE_READ_BYTES:
        raise FaceBonePointExtractError("facebonepoint stored bytes exceed 64 KiB cap")
    return row


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def extract_facebonepoint(
    cpk_path: Path, inventory_path: Path, output_path: Path, manifest_path: Path
) -> dict[str, Any]:
    size = cpk_path.stat().st_size
    if size != PINNED_CPK_SIZE:
        raise FaceBonePointExtractError("dt32 CPK size mismatch")
    cpk_sha = sha256_file(cpk_path)
    if cpk_sha != PINNED_CPK_SHA256:
        raise FaceBonePointExtractError("dt32 CPK SHA-256 mismatch")

    inventory = json.loads(inventory_path.read_text(encoding="utf-8"))
    if (inventory.get("file") != cpk_path.name
            or inventory.get("size_bytes") != PINNED_CPK_SIZE
            or inventory.get("sha256") != PINNED_CPK_SHA256):
        raise FaceBonePointExtractError("dt32 inventory identity differs from pinned CPK")
    entry = exact_facebonepoint_entry(inventory.get("directory_entries"))
    absolute, stored_size, extract_size = cpk_entry_absolute_range(
        inventory["header_values"], entry, size
    )
    if absolute < 0 or stored_size != TARGET_STORED_BYTES or extract_size != TARGET_DECODED_BYTES:
        raise FaceBonePointExtractError("facebonepoint resolved range/size mismatch")
    if absolute > size - stored_size:
        raise FaceBonePointExtractError("facebonepoint stored range exceeds CPK")
    if output_path.exists():
        raise FaceBonePointExtractError(f"refusing to overwrite {output_path}")
    with cpk_path.open("rb") as source:
        source.seek(absolute)
        stored = source.read(stored_size)
    if len(stored) != stored_size:
        raise FaceBonePointExtractError("facebonepoint stored payload is truncated")
    decoded, codec = extract_cpk_payload(
        stored,
        stored_size=stored_size,
        extract_size=extract_size,
        max_output_size=MAX_SOURCE_READ_BYTES,
    )
    if len(decoded) != TARGET_DECODED_BYTES:
        raise FaceBonePointExtractError("facebonepoint decoded size mismatch")
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_bytes(decoded)

    report = {
        "schema": "keeyx.pes18.facebonepoint-source-extract.v1",
        "status": "facebonepoint_payload_extracted_hash_verified",
        "source_cpk": {
            "file": cpk_path.name,
            "bytes": size,
            "sha256": cpk_sha,
            "pinned": True,
        },
        "entry": {
            "path": TARGET_PATH,
            "id": TARGET_ENTRY_ID,
            "relative_cpk_offset": TARGET_FILE_OFFSET,
            "absolute_cpk_offset": absolute,
            "stored_bytes": stored_size,
            "decoded_bytes": len(decoded),
            "codec": codec,
            "stored_sha256": hashlib.sha256(stored).hexdigest(),
            "decoded_sha256": hashlib.sha256(decoded).hexdigest(),
            "output_file": output_path.as_posix(),
        },
        "limitations": [
            "The file is extracted as an opaque byte payload; no record layout, bone mapping, transform or parent semantics are inferred.",
            "A later format-specific parser must validate its internal structure before any semantic use.",
            "This common montage asset is not player100117-owned runtime hierarchy evidence.",
        ],
    }
    manifest_path.parent.mkdir(parents=True, exist_ok=True)
    manifest_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cpk", type=Path, required=True)
    parser.add_argument("--inventory", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, required=True)
    args = parser.parse_args()
    report = extract_facebonepoint(args.cpk, args.inventory, args.output, args.manifest)
    print(json.dumps({
        "status": report["status"],
        "path": report["entry"]["path"],
        "decoded_bytes": report["entry"]["decoded_bytes"],
        "codec": report["entry"]["codec"],
        "sha256": report["entry"]["decoded_sha256"],
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
