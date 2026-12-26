#!/usr/bin/env python3
"""Extract a small, exact allowlist of PES2018 common FACE MODEL references from pinned dt32."""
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
    # Direct script execution puts tools/pes_model (not repository root) first
    # on sys.path; the sibling imports are then the canonical fallback.
    from pes18_x360_database_extract import cpk_entry_absolute_range
    from crilayla import extract_cpk_payload


PINNED_CPK_SIZE = 267567962
PINNED_CPK_SHA256 = "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b"
MAX_FILE_BYTES = 512 * 1024
MAX_DECODED_BYTES = 2 * 1024 * 1024
MAX_TOTAL_DECODED_BYTES = 2 * 1024 * 1024

TARGETS = (
    "common/character1/model/character/face/common/faceHi.model",
    "common/character1/model/character/face/common/headHi.model",
    "common/character1/model/character/face/common/neckHi.model",
    "common/character1/model/character/face/common/eye.model",
    "common/character1/model/character/face/common/eye_new.model",
    "common/character1/model/character/face/common/mouth.model",
)


class CommonFaceExtractError(ValueError):
    pass


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def exact_target_entries(directory_entries: list[dict[str, Any]]) -> dict[str, dict[str, Any]]:
    if not isinstance(directory_entries, list):
        raise CommonFaceExtractError("CPK inventory directory_entries must be a list")
    selected = {}
    for target in TARGETS:
        rows = [row for row in directory_entries if row.get("path") == target]
        if len(rows) != 1:
            raise CommonFaceExtractError(
                f"expected one exact CPK directory entry for {target}, found {len(rows)}"
            )
        row = rows[0]
        try:
            stored_size = int(row["file_size"])
            extract_size = int(row["extract_size"])
        except (KeyError, TypeError, ValueError) as exc:
            raise CommonFaceExtractError(f"{target}: invalid CPK entry size fields") from exc
        if not (0 < stored_size <= MAX_FILE_BYTES):
            raise CommonFaceExtractError(f"{target}: stored size outside 1..512 KiB")
        if not (0 < extract_size <= MAX_DECODED_BYTES):
            raise CommonFaceExtractError(f"{target}: decoded size outside 1..2 MiB")
        selected[target] = row
    decoded_total = sum(int(row["extract_size"]) for row in selected.values())
    if decoded_total > MAX_TOTAL_DECODED_BYTES:
        raise CommonFaceExtractError("common FACE extraction exceeds aggregate 2 MiB cap")
    return selected


def extract_allowlisted_common_models(
    cpk_path: Path, inventory_path: Path, output_dir: Path
) -> dict[str, Any]:
    if cpk_path.stat().st_size != PINNED_CPK_SIZE:
        raise CommonFaceExtractError("dt32 CPK size does not match the pinned release source")
    cpk_sha = sha256_file(cpk_path)
    if cpk_sha != PINNED_CPK_SHA256:
        raise CommonFaceExtractError("dt32 CPK SHA-256 does not match the pinned release source")
    inventory = json.loads(inventory_path.read_text(encoding="utf-8"))
    if (inventory.get("file") != cpk_path.name
            or inventory.get("size_bytes") != PINNED_CPK_SIZE
            or inventory.get("sha256") != PINNED_CPK_SHA256):
        raise CommonFaceExtractError("inventory identity does not match pinned dt32 CPK")
    selected = exact_target_entries(inventory.get("directory_entries"))
    output_dir.mkdir(parents=True, exist_ok=True)
    results = []
    decoded_total = 0
    with cpk_path.open("rb") as source:
        for target in TARGETS:
            row = selected[target]
            absolute, stored_size, extract_size = cpk_entry_absolute_range(
                inventory["header_values"], row, cpk_path.stat().st_size
            )
            if stored_size != int(row["file_size"]) or extract_size != int(row["extract_size"]):
                raise CommonFaceExtractError(f"{target}: CPK range helper size mismatch")
            if absolute < 0 or stored_size <= 0 or absolute > cpk_path.stat().st_size - stored_size:
                raise CommonFaceExtractError(f"{target}: stored CPK range exceeds source file")
            source.seek(absolute)
            stored = source.read(stored_size)
            if len(stored) != stored_size:
                raise CommonFaceExtractError(f"{target}: stored CPK payload is truncated")
            decoded, codec = extract_cpk_payload(
                stored,
                stored_size=stored_size,
                extract_size=extract_size,
                max_output_size=MAX_DECODED_BYTES,
            )
            if len(decoded) != extract_size:
                raise CommonFaceExtractError(f"{target}: decoded size differs from CPK index")
            decoded_total += len(decoded)
            if decoded_total > MAX_TOTAL_DECODED_BYTES:
                raise CommonFaceExtractError("decoded total exceeds aggregate 2 MiB cap")
            filename = Path(target).name
            destination = output_dir / filename
            if destination.exists():
                raise CommonFaceExtractError(f"refusing to overwrite extracted file: {destination}")
            destination.write_bytes(decoded)
            results.append({
                "path": target,
                "directory_id": row.get("id"),
                "absolute_cpk_offset": absolute,
                "stored_bytes": stored_size,
                "stored_sha256": hashlib.sha256(stored).hexdigest(),
                "decoded_bytes": len(decoded),
                "decoded_sha256": hashlib.sha256(decoded).hexdigest(),
                "codec": codec,
                "output_file": destination.as_posix(),
                "model_magic": decoded[:5].decode("ascii", errors="replace"),
            })
    return {
        "schema": "keeyx.pes18.common-face-model-source-extract.v1",
        "status": "all_allowlisted_common_face_models_extracted",
        "source_cpk": {
            "file": cpk_path.name,
            "bytes": cpk_path.stat().st_size,
            "sha256": cpk_sha,
            "pinned": True,
        },
        "allowlist": list(TARGETS),
        "decoded_total_bytes": decoded_total,
        "limits": {
            "max_stored_per_file_bytes": MAX_FILE_BYTES,
            "max_decoded_per_file_bytes": MAX_DECODED_BYTES,
            "max_decoded_total_bytes": MAX_TOTAL_DECODED_BYTES,
        },
        "files": results,
        "limitations": [
            "Only six exact common FACE MODEL entries are extracted; no full CPK unpack is performed.",
            "These are common reference assets, not player100117-owned geometry or embedded renderer-parent tables.",
            "Their palettes and matrices may corroborate or contradict player100117 numerical candidates; they do not establish player-specific parenting or runtime behavior.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cpk", type=Path, required=True)
    parser.add_argument("--inventory", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--output-json", type=Path, required=True)
    args = parser.parse_args()
    report = extract_allowlisted_common_models(args.cpk, args.inventory, args.output_dir)
    args.output_json.parent.mkdir(parents=True, exist_ok=True)
    args.output_json.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "source_cpk_sha256": report["source_cpk"]["sha256"],
        "file_count": len(report["files"]),
        "decoded_total_bytes": report["decoded_total_bytes"],
        "files": [
            {"path": row["path"], "decoded_bytes": row["decoded_bytes"],
             "decoded_sha256": row["decoded_sha256"], "model_magic": row["model_magic"]}
            for row in report["files"]
        ],
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
