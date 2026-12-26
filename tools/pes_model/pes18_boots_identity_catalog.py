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
import struct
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


BOOT_RECORD_SIZE = 304
BOOT_FIELD_BYTES = 100


def parse_boots_bin(data: bytes) -> dict[str, Any]:
    """Parse the 304-byte Boots.bin rows using the original DT10 payload layout.

    Each row is a 4-byte prefix (uint16 big-endian boot ID plus two opaque
    bytes), followed by three 100-byte NUL-padded UTF-8 fields:
    colorway, material/description, and retail model name.
    """
    if not isinstance(data, bytes) or not data or len(data) % BOOT_RECORD_SIZE:
        raise BootsIdentityCatalogError(
            f"Boots.bin length must be a non-zero multiple of {BOOT_RECORD_SIZE} bytes"
        )
    record_count = len(data) // BOOT_RECORD_SIZE
    if record_count > 512:
        raise BootsIdentityCatalogError(f"Boots.bin record count exceeds 512: {record_count}")

    rows: list[dict[str, Any]] = []
    seen_ids: set[int] = set()
    previous_id = -1
    for index in range(record_count):
        offset = index * BOOT_RECORD_SIZE
        record = data[offset:offset + BOOT_RECORD_SIZE]
        prefix = record[:4]
        boot_id = int.from_bytes(prefix[:2], "big")
        if boot_id <= 0 or boot_id in seen_ids:
            raise BootsIdentityCatalogError(
                f"Boots.bin row {index}: zero or duplicate uint16be boot ID {boot_id}"
            )
        if boot_id <= previous_id:
            raise BootsIdentityCatalogError("Boots.bin boot IDs are not strictly increasing")
        seen_ids.add(boot_id)
        previous_id = boot_id

        values: list[str] = []
        for field_index, field_name in enumerate(("colorway", "material_description", "model_name")):
            start = 4 + field_index * BOOT_FIELD_BYTES
            raw = record[start:start + BOOT_FIELD_BYTES]
            if len(raw) != BOOT_FIELD_BYTES:
                raise BootsIdentityCatalogError(
                    f"Boots.bin row {index}: truncated {field_name} field"
                )
            terminator = raw.find(b"\0")
            field_bytes = raw if terminator < 0 else raw[:terminator]
            if terminator >= 0 and any(raw[terminator + 1:]):
                raise BootsIdentityCatalogError(
                    f"Boots.bin row {index}: non-zero padding in {field_name}"
                )
            try:
                value = field_bytes.decode("utf-8", "strict").strip()
            except UnicodeDecodeError as exc:
                raise BootsIdentityCatalogError(
                    f"Boots.bin row {index}: {field_name} is not valid UTF-8"
                ) from exc
            if not value:
                raise BootsIdentityCatalogError(
                    f"Boots.bin row {index}: empty {field_name}"
                )
            values.append(value)

        rows.append({
            "row_index": index,
            "record_offset": offset,
            "boot_id": boot_id,
            "opaque_prefix_tail_hex": prefix[2:].hex(),
            "colorway": values[0],
            "material_description": values[1],
            "model_name": values[2],
        })

    return {
        "record_size_bytes": BOOT_RECORD_SIZE,
        "record_count": record_count,
        "id_encoding": "uint16 big-endian at record offset +0",
        "prefix_layout": ["boot_id:uint16be", "opaque_2_bytes"],
        "text_fields": [
            "colorway:utf8[100]",
            "material_description:utf8[100]",
            "model_name:utf8[100]",
        ],
        "rows": rows,
    }


def classify_model_family(model_name: str) -> dict[str, str | None]:
    """Map exact Boots.bin product-line names to common brand/family labels.

    The source database contains model names, not a separate manufacturer
    column; brand attribution is therefore explicitly recorded as a family-name
    classification rather than represented as a raw database field.
    """
    name = str(model_name or "").strip()
    upper = name.upper()
    rules = (
        ("X17+", "Adidas", "X"),
        ("ACE 17+", "Adidas", "ACE"),
        ("NEMEZIZ", "Adidas", "Nemeziz"),
        ("MAGISTA", "Nike", "Magista"),
        ("MERCURIAL", "Nike", "Mercurial"),
        ("TIEMPO", "Nike", "Tiempo"),
        ("HYPERVENOM", "Nike", "Hypervenom"),
        ("PUMA ONE", "PUMA", "ONE"),
        ("EVOPOWER", "PUMA", "evoPOWER"),
        ("MEDUSAE", "PUMA", "Medusae"),
        ("VELOCITA", "PUMA", "Velocita"),
        ("MORELIA", "Mizuno", "Morelia"),
        ("REBULA", "Mizuno", "Rebula"),
        ("VISARO", "New Balance", "Visaro"),
        ("FURON", "New Balance", "Furon"),
        ("WEPES", "WEPES / Generic", name),
    )
    for token, brand, series in rules:
        if token in upper:
            return {"brand": brand, "series": series}
    return {"brand": None, "series": None}


def build_identity_crosswalk(
    boots_rows: list[dict[str, Any]],
    thumbnail_rows: list[dict[str, Any]],
    dt33_entries: list[dict[str, Any]],
) -> dict[str, Any]:
    """Require exact Boots.bin ID == Spike thumbnail ID == DT33 k#### folder."""
    thumbnails_by_id: dict[int, set[str]] = {}
    for row in thumbnail_rows:
        boot_id = int(row["boot_id"])
        thumbnails_by_id.setdefault(boot_id, set()).add(str(row["variant"]).lower())

    dt33_paths = {
        normalized_path(row.get("path"))
        for row in dt33_entries
    }
    model_codes = {
        int(match.group(1))
        for path in dt33_paths
        if (match := re.fullmatch(
            r"common/character0/model/character/boots/k(\d{4})/boots\.model",
            path,
            re.IGNORECASE,
        ))
    }
    boots_ids = {int(row["boot_id"]) for row in boots_rows}
    thumbnail_ids = set(thumbnails_by_id)
    if boots_ids != thumbnail_ids:
        raise BootsIdentityCatalogError(
            "Boots.bin IDs do not exactly match Spike IDs: "
            f"missing_thumbnails={sorted(boots_ids-thumbnail_ids)}, "
            f"extra_thumbnails={sorted(thumbnail_ids-boots_ids)}"
        )
    if boots_ids != model_codes:
        raise BootsIdentityCatalogError(
            "Boots.bin IDs do not exactly match DT33 boots.model folders: "
            f"missing_models={sorted(boots_ids-model_codes)}, "
            f"extra_models={sorted(model_codes-boots_ids)}"
        )

    crosswalk_rows: list[dict[str, Any]] = []
    for row in boots_rows:
        boot_id = int(row["boot_id"])
        folder = f"k{boot_id:04d}"
        prefix = f"common/character0/model/character/boots/{folder}/"
        required = (
            prefix + "boots.model",
            prefix + "boots.mtl",
            prefix + f"k{boot_id:04d}_c.dds",
            prefix + f"k{boot_id:04d}_n.dds",
            prefix + f"k{boot_id:04d}_sr.dds",
        )
        missing_assets = [path for path in required if path not in dt33_paths]
        if missing_assets:
            raise BootsIdentityCatalogError(
                f"{folder}: required runtime model/material/texture files missing: {missing_assets}"
            )
        variants = thumbnails_by_id[boot_id]
        if not {"t", "l"}.issubset(variants):
            raise BootsIdentityCatalogError(
                f"{folder}: both Spike thumbnail variants _t and _l are required; got {sorted(variants)}"
            )
        family = classify_model_family(row["model_name"])
        crosswalk_rows.append({
            **row,
            "runtime_model_code": boot_id,
            "runtime_model_folder": folder,
            "runtime_source_paths": list(required),
            "thumbnail_variants": sorted(variants),
            "thumbnail_paths": [
                f"{SPIKE_ROOT}{folder}_{variant}.dds"
                for variant in sorted(variants)
            ],
            **family,
            "brand_attribution_method": (
                "recognized product-family name in Boots.bin model_name"
                if family["brand"] and family["brand"] != "WEPES / Generic"
                else "generic WEPES model name; manufacturer not stated"
            ),
        })

    coverage = {
        "Adidas": {
            "X": any(x["brand"] == "Adidas" and x["series"] == "X" for x in crosswalk_rows),
            "Predator": any("PREDATOR" in x["model_name"].upper() for x in crosswalk_rows),
            "Copa": any("COPA" in x["model_name"].upper() for x in crosswalk_rows),
        },
        "PUMA": {
            "Future": any("FUTURE" in x["model_name"].upper() for x in crosswalk_rows),
            "Ultra": any("ULTRA" in x["model_name"].upper() for x in crosswalk_rows),
            "King": any(re.search(r"\bKING\b", x["model_name"].upper()) for x in crosswalk_rows),
            "Other PES18 lines": any(x["brand"] == "PUMA" for x in crosswalk_rows),
        },
        "Mizuno": {
            "Morelia": any(x["brand"] == "Mizuno" and x["series"] == "Morelia" for x in crosswalk_rows),
            "Rebula": any(x["brand"] == "Mizuno" and x["series"] == "Rebula" for x in crosswalk_rows),
        },
        "New Balance": {
            "Furon": any(x["brand"] == "New Balance" and x["series"] == "Furon" for x in crosswalk_rows),
            "Tekela": any("TEKELA" in x["model_name"].upper() for x in crosswalk_rows),
            "Other PES18 lines": any(x["brand"] == "New Balance" for x in crosswalk_rows),
        },
    }
    return {
        "boots_bin_record_count": len(boots_rows),
        "thumbnail_id_count": len(thumbnails_by_id),
        "dt33_model_folder_count": len(model_codes),
        "all_boots_ids_match_thumbnails": boots_ids == thumbnail_ids,
        "all_boots_ids_match_dt33_model_folders": boots_ids == model_codes,
        "all_runtime_model_material_texture_paths_present": True,
        "both_spike_thumbnail_variants_present_for_every_id": True,
        "brand_column_present_in_source_database": False,
        "brand_attribution_note": (
            "Boots.bin stores a retail model_name field, not an explicit manufacturer column. "
            "Brand labels for recognized Adidas, Nike, PUMA, Mizuno, and New Balance product "
            "families are classifications from those exact source model names."
        ),
        "requested_series_coverage": coverage,
        "entries": crosswalk_rows,
    }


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
    dt33_cpk: Path,
    dt33_inventory_path: Path,
    output_dir: Path,
) -> dict[str, Any]:
    dt10 = _load_inventory(dt10_cpk, dt10_inventory_path)
    dt15 = _load_inventory(dt15_cpk, dt15_inventory_path)
    dt33 = _load_inventory(dt33_cpk, dt33_inventory_path)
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

    boots_database = parse_boots_bin(database)
    identity_crosswalk = build_identity_crosswalk(
        boots_database["rows"],
        thumbnail_rows,
        dt33["directory_entries"],
    )

    report = {
        "format": "keeyx-pes18-boots-identity-catalog-v2",
        "status": "source_identity_crosswalk_verified",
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
        "boots_database": {
            "path": BOOTS_DATABASE_PATH,
            "bytes": len(database),
            "sha256": sha256(database),
            "record_schema": {
                "record_size_bytes": boots_database["record_size_bytes"],
                "record_count": boots_database["record_count"],
                "id_encoding": boots_database["id_encoding"],
                "prefix_layout": boots_database["prefix_layout"],
                "text_fields": boots_database["text_fields"],
            },
        },
        "thumbnail_count": len(thumbnail_rows),
        "thumbnail_ids": sorted({row["boot_id"] for row in thumbnail_rows}),
        "thumbnails": thumbnail_rows,
        "identity_crosswalk": identity_crosswalk,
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
    parser.add_argument("--dt33-cpk", type=Path, required=True)
    parser.add_argument("--dt33-inventory", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = build_catalog(
            args.dt10_cpk, args.dt10_inventory, args.dt15_cpk,
            args.dt15_inventory, args.dt33_cpk, args.dt33_inventory, args.output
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
        "identity_crosswalk": {
            "boots_bin_record_count": (report.get("identity_crosswalk") or {}).get("boots_bin_record_count"),
            "all_boots_ids_match_thumbnails": (report.get("identity_crosswalk") or {}).get("all_boots_ids_match_thumbnails"),
            "all_boots_ids_match_dt33_model_folders": (report.get("identity_crosswalk") or {}).get("all_boots_ids_match_dt33_model_folders"),
            "requested_series_coverage": (report.get("identity_crosswalk") or {}).get("requested_series_coverage"),
        },
        "error": report.get("error"),
        "output": str(args.output),
    }, ensure_ascii=False))
    return 0 if report.get("status") == "source_identity_crosswalk_verified" else 2


if __name__ == "__main__":
    raise SystemExit(main())
