#!/usr/bin/env python3
"""Extract PES18 retail Boots.bin and Spike thumbnails as identity evidence.

The script does not infer brand/model names. It preserves original database and
thumbnail payloads so a later, evidence-backed crosswalk can map Edit IDs to
thumbnail IDs and runtime k#### mesh folders.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path
from typing import Any

try:
    from .pes18_playersuit_skin_glb_export import read_entry_payload
    from .pes18_player_boots_audit import validate_dds_mip_chain
except ImportError:
    from pes18_playersuit_skin_glb_export import read_entry_payload
    from pes18_player_boots_audit import validate_dds_mip_chain

BOOTS_DATABASE_PATH = "common/etc/pesdb/Boots.bin"
SPIKE_ROOT = "common/render/thumbnail/spike/"
SPIKE_FILE = re.compile(r"^(?:e)?k(?P<boot_id>\d{4})_(?P<variant>[A-Za-z0-9_-]+)\.dds$", re.IGNORECASE)
MAX_DATABASE_BYTES = 16 * 1024 * 1024
MAX_THUMBNAIL_BYTES = 2 * 1024 * 1024
MAX_THUMBNAIL_COUNT = 1024


class BootsIdentityCatalogError(ValueError):
    """A source CPK or selected boots identity asset failed a safety gate."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def normalized_path(value: Any) -> str:
    return str(value or "").replace("\\", "/")


def select_boots_database(entries: list[dict[str, Any]]) -> dict[str, Any]:
    matches = [row for row in entries if normalized_path(row.get("path")) == BOOTS_DATABASE_PATH]
    if len(matches) != 1:
        raise BootsIdentityCatalogError(
            f"expected exactly one {BOOTS_DATABASE_PATH}, found {len(matches)}"
        )
    row = matches[0]
    size = row.get("file_size")
    extract_size = row.get("extract_size")
    if not isinstance(size, int) or not isinstance(extract_size, int):
        raise BootsIdentityCatalogError("Boots.bin is missing integer CPK sizes")
    if size <= 0 or extract_size <= 0 or max(size, extract_size) > MAX_DATABASE_BYTES:
        raise BootsIdentityCatalogError("Boots.bin exceeds the 16 MiB bounded extraction cap")
    return row


def select_spike_thumbnails(entries: list[dict[str, Any]]) -> list[tuple[str, dict[str, Any]]]:
    selected: list[tuple[str, dict[str, Any]]] = []
    seen: set[str] = set()
    for row in entries:
        path = normalized_path(row.get("path"))
        if not path.startswith(SPIKE_ROOT):
            continue
        relative = path[len(SPIKE_ROOT):]
        if not relative or "/" in relative:
            continue
        match = SPIKE_FILE.fullmatch(relative)
        if not match:
            continue
        folded = relative.casefold()
        if folded in seen:
            raise BootsIdentityCatalogError(f"duplicate Spike thumbnail path: {relative}")
        seen.add(folded)
        size = row.get("file_size")
        extract_size = row.get("extract_size")
        if not isinstance(size, int) or not isinstance(extract_size, int):
            raise BootsIdentityCatalogError(f"{relative}: missing integer CPK sizes")
        if size <= 0 or extract_size <= 0 or max(size, extract_size) > MAX_THUMBNAIL_BYTES:
            raise BootsIdentityCatalogError(f"{relative}: thumbnail exceeds the 2 MiB extraction cap")
        selected.append((relative, row))
    if not selected:
        raise BootsIdentityCatalogError(f"no k####_*.dds thumbnails found under {SPIKE_ROOT}")
    if len(selected) > MAX_THUMBNAIL_COUNT:
        raise BootsIdentityCatalogError(
            f"Spike thumbnail count exceeds {MAX_THUMBNAIL_COUNT}: {len(selected)}"
        )
    return sorted(selected, key=lambda item: item[0].casefold())


def _load_inventory(cpk_path: Path, inventory_path: Path) -> dict[str, Any]:
    if not cpk_path.is_file() or not inventory_path.is_file():
        raise FileNotFoundError(f"missing CPK or inventory: {cpk_path.name}")
    inventory = json.loads(inventory_path.read_text(encoding="utf-8"))
    if inventory.get("size_bytes") not in (None, cpk_path.stat().st_size):
        raise BootsIdentityCatalogError(f"{cpk_path.name}: inventory size differs from CPK source")
    header = inventory.get("header_values")
    entries = inventory.get("directory_entries")
    if not isinstance(header, dict) or not isinstance(entries, list):
        raise BootsIdentityCatalogError(f"{cpk_path.name}: inventory has no validated CPK header/TOC")
    return inventory


def build_catalog(
    dt10_cpk: Path,
    dt10_inventory_path: Path,
    dt15_cpk: Path,
    dt15_inventory_path: Path,
    output_dir: Path,
) -> dict[str, Any]:
    dt10 = _load_inventory(dt10_cpk, dt10_inventory_path)
    dt15 = _load_inventory(dt15_cpk, dt15_inventory_path)
    database_row = select_boots_database(dt10["directory_entries"])
    thumbnails = select_spike_thumbnails(dt15["directory_entries"])
    output_dir.mkdir(parents=True, exist_ok=True)

    database, database_source, database_wrapper = read_entry_payload(
        dt10_cpk, dt10["header_values"], dt10["directory_entries"], BOOTS_DATABASE_PATH
    )
    if len(database) > MAX_DATABASE_BYTES:
        raise BootsIdentityCatalogError("decoded Boots.bin exceeds 16 MiB")
    database_path = output_dir / "Boots.bin"
    database_path.write_bytes(database)

    thumbnail_dir = output_dir / "spike"
    thumbnail_dir.mkdir(parents=True, exist_ok=True)
    thumbnail_rows = []
    for relative, row in thumbnails:
        source_path = SPIKE_ROOT + relative
        decoded, source, _wrapper = read_entry_payload(
            dt15_cpk, dt15["header_values"], dt15["directory_entries"], source_path
        )
        dds = validate_dds_mip_chain(decoded)
        output = thumbnail_dir / relative
        output.write_bytes(decoded)
        match = SPIKE_FILE.fullmatch(relative)
        assert match is not None
        thumbnail_rows.append({
            "path": source_path,
            "file_name": relative,
            "boot_id": int(match.group("boot_id")),
            "variant": match.group("variant").lower(),
            "source": source,
            "dds": dds,
            "output_file": str(output.relative_to(output_dir)),
        })

    report = {
        "format": "keeyx-pes18-boots-identity-catalog-v1",
        "status": "source_assets_extracted",
        "source_cpk": {
            "dt10": {
                "name": dt10_cpk.name,
                "bytes": dt10_cpk.stat().st_size,
                "sha256": _sha_file(dt10_cpk),
                "boots_database_path": BOOTS_DATABASE_PATH,
                "boots_database_row": database_row,
                "boots_database_source": database_source,
                "boots_database_decoded_bytes": len(database),
                "boots_database_decoded_sha256": sha256(database),
                "boots_database_output": database_path.name,
                "cpk_decoded_wrapper_bytes": len(database_wrapper),
            },
            "dt15": {
                "name": dt15_cpk.name,
                "bytes": dt15_cpk.stat().st_size,
                "sha256": _sha_file(dt15_cpk),
                "spike_directory_entry_count": len(thumbnails),
            },
        },
        "thumbnail_count": len(thumbnail_rows),
        "thumbnail_ids": sorted({row["boot_id"] for row in thumbnail_rows}),
        "thumbnails": thumbnail_rows,
        "identity_crosswalk": {
            "boots_bin_schema_parsed": False,
            "thumbnail_to_model_folder_mapping_verified": False,
            "brand_names_verified": False,
            "model_series_verified": False,
            "reason": (
                "The original Boots.bin and Spike DDS payloads are extracted and hash-validated. "
                "Their binary record schema and per-ID product identity still require explicit parsing/"
                "visual verification; no brand or model names are guessed."
            ),
        },
        "runtime_gates": {
            "boots_mesh_skinning_verified": False,
            "boots_shader_equivalence_verified": False,
            "boots_renderer_attachment_verified": False,
            "match_gameplay_boot_selection_verified": False,
        },
    }
    (output_dir / "boots-identity-catalog.json").write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    return report


def _sha_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(8 * 1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dt10-cpk", type=Path, required=True)
    parser.add_argument("--dt10-inventory", type=Path, required=True)
    parser.add_argument("--dt15-cpk", type=Path, required=True)
    parser.add_argument("--dt15-inventory", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = build_catalog(
            args.dt10_cpk, args.dt10_inventory, args.dt15_cpk,
            args.dt15_inventory, args.output
        )
    except Exception as exc:
        args.output.mkdir(parents=True, exist_ok=True)
        report = {
            "format": "keeyx-pes18-boots-identity-catalog-v1",
            "status": "rejected",
            "error": str(exc)[:1500],
        }
        (args.output / "boots-identity-catalog.json").write_text(
            json.dumps(report, indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8",
        )
    print(json.dumps({
        "status": report.get("status"),
        "boots_database_bytes": (
            (report.get("source_cpk") or {}).get("dt10", {}).get("boots_database_decoded_bytes")
        ),
        "thumbnail_count": report.get("thumbnail_count", 0),
        "thumbnail_ids": report.get("thumbnail_ids", []),
        "identity_crosswalk": report.get("identity_crosswalk"),
        "error": report.get("error"),
        "output": str(args.output),
    }, ensure_ascii=False))
    return 0 if report.get("status") == "source_assets_extracted" else 2


if __name__ == "__main__":
    raise SystemExit(main())
