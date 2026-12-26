#!/usr/bin/env python3
"""Extract hash-pinned PES18 DT32 body, clothing and uniform source candidates.

The output is a bounded, provenance-preserving source pack for inspection. It does
not assign a player identity, invent kit colours, or approve a render assembly.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
import zlib
import xml.etree.ElementTree as ET
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .pes18_x360_database_extract import cpk_entry_absolute_range, decode_wesys_payload
    from .crilayla import extract_cpk_payload
    from .pes2018_model_structarray_probe import inspect as inspect_model
except ImportError:
    from pes18_x360_database_extract import cpk_entry_absolute_range, decode_wesys_payload
    from crilayla import extract_cpk_payload
    from pes2018_model_structarray_probe import inspect as inspect_model

PINNED_CPK_BYTES = 267_567_962
PINNED_CPK_SHA256 = "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b"
MAX_ENTRY_BYTES = 16 * 1024 * 1024
MAX_TOTAL_OUTPUT_BYTES = 256 * 1024 * 1024

REQUIRED_PATHS = (
    "common/character1/model/character/body/body.skl",
    "common/character1/model/character/body/arm.model",
    "common/character1/model/character/body/arm_cap.model",
    "common/character1/model/character/body/arm_half.model",
    "common/character1/model/character/body/thigh_long.model",
    "common/character1/model/character/body/thigh_middle.model",
    "common/character1/model/character/body/thigh_short.model",
    "common/character1/model/character/parts/polo_shirt/polo_shirt.model",
    "common/character1/model/character/parts/polo_shirt/polo_shirt.mtl",
    "common/character1/model/character/parts/polo_shirt/polo_shirt.xml",
    "common/character1/model/character/parts/polo_shirt/polo_shirt_c.dds",
    "common/character1/model/character/parts/polo_shirt/polo_shirt_n.dds",
    "common/character1/model/character/parts/polo_shirt/polo_shirt_r.dds",
    "common/character1/model/character/parts/polo_shirt/polo_shirt_s.dds",
    "common/character1/model/character/parts/playersuit/playersuit.model",
    "common/character1/model/character/parts/playersuit/playersuit.mtl",
    "common/character1/model/character/parts/playersuit/playersuit.xml",
    "common/character1/model/character/parts/playersuit/playersuit_bsm.dds",
    "common/character1/model/character/parts/playersuit/playersuit_nrm.dds",
    "common/character1/model/character/parts/playersuit/playersuit_rgm.dds",
    "common/character1/model/character/parts/playersuit/playersuit_spe.dds",
    "common/character1/model/character/uniform/nocloth/pants_in_sub.model",
    "common/character1/model/character/uniform/nocloth/pants_out_sub.model",
    "common/character1/model/character/uniform/nocloth/shirt_in.model",
    "common/character1/model/character/uniform/nocloth/shirt_in_tight.model",
    "common/character1/model/character/uniform/nocloth/socks_long.model",
    "common/character1/model/character/uniform/common/uniform.mtl",
    "common/character1/model/character/uniform/common/pants_nrm.DDS",
    "common/character1/model/character/uniform/common/shirts_nrm.DDS",
    "common/character1/model/character/uniform/common/shirts_tight_nrm.dds",
    "common/character1/model/character/uniform/common/socks_nrm.dds",
    "common/character1/model/character/uniform/common/specular.dds",
    "common/character1/model/character/uniform/uniform_config.xml",
)

def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def safe_relative_path(raw: str) -> str:
    value = str(raw or "").replace("\\", "/")
    path = PurePosixPath(value)
    if (not value or "\x00" in value or path.is_absolute()
            or any(part in ("", ".", "..") for part in value.split("/"))):
        raise ValueError(f"unsafe CPK entry path: {raw!r}")
    return path.as_posix()

def select_paths(directory_entries: list[dict[str, Any]]) -> list[str]:
    available: dict[str, list[dict[str, Any]]] = {}
    for row in directory_entries:
        path = safe_relative_path(str(row.get("path", "")))
        available.setdefault(path.casefold(), []).append(row)

    missing = [path for path in REQUIRED_PATHS if len(available.get(path.casefold(), [])) != 1]
    if missing:
        raise ValueError("missing/non-unique required CPK source entries: " + ", ".join(missing))

    chosen = set(REQUIRED_PATHS)
    for row in directory_entries:
        path = safe_relative_path(str(row.get("path", "")))
        lower = path.casefold()
        if lower.startswith("common/character1/model/character/uniform/edit/") and lower.endswith(".dds"):
            chosen.add(path)
        if lower.startswith("common/character1/model/character/uniform/common/") and lower.endswith(".dds"):
            chosen.add(path)
        if lower.startswith("common/character1/model/character/boots/") and lower.endswith(".dds"):
            chosen.add(path)
    return sorted(chosen, key=str.casefold)

def resolve_uniform_config_references(
    config_bytes: bytes,
    material_bytes: bytes,
    available_paths: list[str],
) -> dict[str, Any]:
    """Resolve model/material/texture files referenced by uniform_config.xml and uniform.mtl."""
    uniform_root = PurePosixPath("common/character1/model/character/uniform")
    available: dict[str, list[str]] = {}
    for raw in available_paths:
        path = safe_relative_path(raw)
        available.setdefault(path.casefold(), []).append(path)

    references: list[dict[str, str]] = []

    def add_reference(raw_value: str, owner: str, base: PurePosixPath) -> None:
        raw = str(raw_value or "").strip().replace("\\", "/")
        if not raw:
            return
        if raw.startswith("./"):
            candidate = base / raw[2:]
        elif raw.startswith("model/character/"):
            candidate = PurePosixPath("common/character1") / raw
        else:
            return
        try:
            resolved = safe_relative_path(candidate.as_posix())
        except ValueError:
            return
        references.append({"owner": owner, "raw": raw, "path": resolved})

    try:
        config_root = ET.fromstring(config_bytes)
    except ET.ParseError as exc:
        raise ValueError(f"uniform_config.xml is invalid XML: {exc}") from exc
    config_path = "common/character1/model/character/uniform/uniform_config.xml"
    for element in config_root.iter():
        for attribute in ("path", "material"):
            value = element.attrib.get(attribute)
            if value:
                add_reference(value, f"uniform_config:{element.tag}:{attribute}", uniform_root)

    material_path = "common/character1/model/character/uniform/common/uniform.mtl"
    try:
        material_root = ET.fromstring(material_bytes)
    except ET.ParseError as exc:
        raise ValueError(f"uniform.mtl is invalid XML: {exc}") from exc
    for element in material_root.iter("sampler"):
        value = element.attrib.get("path")
        if value:
            add_reference(value, f"uniform.mtl:{element.attrib.get('name','sampler')}", uniform_root / "common")

    unique = {}
    for row in references:
        unique.setdefault(row["path"].casefold(), row)
    resolved_rows = []
    missing_rows = []
    selected = []
    for row in unique.values():
        matches = available.get(row["path"].casefold(), [])
        if len(matches) == 1:
            resolved = {**row, "resolved_path": matches[0], "status": "found"}
            resolved_rows.append(resolved)
            selected.append(matches[0])
        else:
            basename = PurePosixPath(row["path"]).name.casefold()
            basename_candidates = sorted(
                {path for paths in available.values() for path in paths
                 if PurePosixPath(path).name.casefold() == basename},
                key=str.casefold,
            )
            missing_rows.append({
                **row,
                "status": "missing" if not matches else "ambiguous",
                "match_count": len(matches),
                "basename_candidates": basename_candidates,
            })
    return {
        "reference_count": len(references),
        "unique_reference_count": len(unique),
        "found_count": len(resolved_rows),
        "missing_count": len(missing_rows),
        "references": resolved_rows,
        "unresolved_references": missing_rows,
        "selected_paths": sorted(set(selected), key=str.casefold),
        "config_path": config_path,
        "material_path": material_path,
    }

def decode_asset_container(raw: bytes) -> tuple[bytes, dict[str, Any]]:
    """Decode strict WESYS containers in either observed DT32 field byte order.

    A WESYS marker is accepted only when one byte-order interpretation exactly
    matches the stored compressed length and remains within the output cap.
    Other payloads are passed through unchanged and validated by file type.
    """
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        return raw, {"format": "raw", "is_wesys": False}

    candidates = []
    for byte_order in ("big", "little"):
        compressed_size = int.from_bytes(raw[8:12], byte_order)
        uncompressed_size = int.from_bytes(raw[12:16], byte_order)
        if (compressed_size == len(raw) - 16
                and 0 < uncompressed_size <= MAX_ENTRY_BYTES):
            candidates.append((byte_order, compressed_size, uncompressed_size))
    if len(candidates) != 1:
        raise ValueError(
            "WESYS marker found but no unique bounded size interpretation matches "
            f"(bytes={len(raw)}, candidates={candidates})"
        )

    byte_order, compressed_size, uncompressed_size = candidates[0]
    decoder = zlib.decompressobj()
    try:
        decoded = decoder.decompress(raw[16:], uncompressed_size + 1)
        if len(decoded) > uncompressed_size or decoder.unconsumed_tail:
            raise ValueError("WESYS output exceeds its declared bound")
        decoded += decoder.flush(uncompressed_size + 1 - len(decoded))
    except zlib.error as exc:
        raise ValueError(f"invalid WESYS zlib stream: {exc}") from exc
    if (len(decoded) != uncompressed_size or not decoder.eof
            or decoder.unused_data or decoder.unconsumed_tail):
        raise ValueError("WESYS stream is incomplete, trailing, or size-mismatched")
    return decoded, {
        "format": "wesys_zlib",
        "is_wesys": True,
        "size_field_byte_order": byte_order,
        "compressed_size": compressed_size,
        "uncompressed_size": uncompressed_size,
        "zlib_header_hex": raw[16:18].hex(),
    }

def extract_pack(cpk_path: Path, inventory_path: Path, output_dir: Path) -> dict[str, Any]:
    if not cpk_path.is_file() or not inventory_path.is_file():
        raise FileNotFoundError("pinned CPK and inventory JSON are required")
    if cpk_path.stat().st_size != PINNED_CPK_BYTES:
        raise ValueError("DT32 CPK size does not match the pinned source")
    digest = hashlib.sha256()
    with cpk_path.open("rb") as stream:
        for block in iter(lambda: stream.read(8 * 1024 * 1024), b""):
            digest.update(block)
    source_hash = digest.hexdigest()
    if source_hash != PINNED_CPK_SHA256:
        raise ValueError("DT32 CPK SHA-256 does not match the pinned source")

    inventory = json.loads(inventory_path.read_text(encoding="utf-8"))
    if inventory.get("size_bytes") != cpk_path.stat().st_size:
        raise ValueError("inventory size does not match source CPK")
    header = inventory.get("header_values")
    entries = inventory.get("directory_entries")
    if not isinstance(header, dict) or not isinstance(entries, list):
        raise ValueError("CPK inventory is missing header or directory entries")

    base_paths = select_paths(entries)
    by_path = {safe_relative_path(str(row.get("path", ""))).casefold(): row for row in entries}

    def decode_entry(relative: str) -> tuple[bytes, bytes, dict[str, Any], dict[str, Any]]:
        entry = by_path[relative.casefold()]
        stored_size = entry.get("file_size")
        extract_size = entry.get("extract_size")
        if not isinstance(stored_size, int) or not isinstance(extract_size, int):
            raise ValueError(f"{relative}: invalid CPK size metadata")
        if stored_size <= 0 or extract_size <= 0 or max(stored_size, extract_size) > MAX_ENTRY_BYTES:
            raise ValueError(f"{relative}: source entry exceeds the bounded extraction limit")
        absolute, checked_stored, checked_extract = cpk_entry_absolute_range(
            header, entry, cpk_path.stat().st_size
        )
        if (checked_stored, checked_extract) != (stored_size, extract_size):
            raise ValueError(f"{relative}: CPK range validator disagrees with TOC")
        with cpk_path.open("rb") as source:
            source.seek(absolute)
            stored = source.read(stored_size)
        if len(stored) != stored_size:
            raise ValueError(f"{relative}: short CPK read")
        cpk_decoded, codec = extract_cpk_payload(
            stored, stored_size=stored_size, extract_size=extract_size,
            max_output_size=MAX_ENTRY_BYTES
        )
        payload, wesys = decode_asset_container(cpk_decoded)
        return payload, cpk_decoded, {
            "path": relative,
            "cpk_file_id": entry.get("id"),
            "cpk_absolute_offset": absolute,
            "cpk_stored_bytes": len(stored),
            "cpk_stored_sha256": sha256(stored),
            "cpk_decoded_bytes": len(cpk_decoded),
            "cpk_decoded_sha256": sha256(cpk_decoded),
            "cpk_codec": codec,
            "wesys": wesys,
        }, entry

    config_path = "common/character1/model/character/uniform/uniform_config.xml"
    mtl_path = "common/character1/model/character/uniform/common/uniform.mtl"
    config_payload, _, _, _ = decode_entry(config_path)
    mtl_payload, _, _, _ = decode_entry(mtl_path)
    reference_audit = resolve_uniform_config_references(
        config_payload, mtl_payload,
        [safe_relative_path(str(row.get("path", ""))) for row in entries]
    )
    paths = sorted(set(base_paths) | set(reference_audit["selected_paths"]), key=str.casefold)
    rows: list[dict[str, Any]] = []
    total = 0
    output_dir.mkdir(parents=True, exist_ok=True)
    for relative in paths:
        payload, cpk_decoded, source_meta, entry = decode_entry(relative)
        stored_size = source_meta["cpk_stored_bytes"]
        absolute = source_meta["cpk_absolute_offset"]
        cpk_decoded = cpk_decoded
        if relative.lower().endswith(".model") and not payload.startswith(b"MODEL"):
            raise ValueError(f"{relative}: decoded asset is not a MODEL payload")
        if relative.lower().endswith(".dds") and not payload.startswith(b"DDS "):
            raise ValueError(f"{relative}: decoded asset is not a DDS texture")
        if relative.lower().endswith(".skl") and not cpk_decoded[3:8] == b"WESYS":
            raise ValueError(f"{relative}: body.skl source is not a WESYS wrapper")
        total += len(payload)
        if total > MAX_TOTAL_OUTPUT_BYTES:
            raise ValueError("selected DT32 asset pack exceeds the 256 MiB aggregate cap")

        out_path = output_dir / PurePosixPath(relative)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        # Preserve the source WESYS wrapper for SKL because the audited SKL
        # parser consumes that envelope; models/textures are emitted decoded.
        output_payload = cpk_decoded if relative.lower().endswith(".skl") else payload
        out_path.write_bytes(output_payload)

        row: dict[str, Any] = {
            **source_meta,
            "decoded_payload_bytes": len(payload),
            "decoded_payload_sha256": sha256(payload),
            "output_bytes": len(output_payload),
            "output_sha256": sha256(output_payload),
        }

        if relative.lower().endswith(".model"):
            model_path = out_path
            try:
                model = inspect_model(model_path, allow_incomplete_skinning=True)
            except ValueError as exc:
                reason = str(exc)
                if "non-unit normal/tangent vector in field 16" not in reason:
                    raise
                # Preserve the untouched source candidate and record the exact
                # strict-validator rejection. Never normalize/rewrite tangent data.
                row["model_v19"] = {
                    "validated": False,
                    "validation_status": "rejected_strict_vector_magnitude_gate",
                    "validation_error": reason,
                    "source_preserved_without_rewrite": True,
                }
            else:
                row["model_v19"] = {
                    "validated": bool(model.get("validated")),
                    "version": model.get("model_version"),
                    "bone_count": model.get("bone_name_count"),
                    "geometry_count": model.get("geometry_count"),
                    "mesh_count": model.get("mesh_count"),
                    "vertices": sum(int(g.get("vertex_count", 0)) for g in model.get("geometries", [])),
                    "triangles": sum(int(g.get("triangle_count", 0)) for g in model.get("geometries", [])),
                    "skinning_statuses": [g.get("skinning_descriptor_status") for g in model.get("geometries", [])],
                    "bone_names": model.get("bone_names", []),
                    "materials": model.get("materials", []),
                    "meshes": model.get("meshes", []),
                }

        rows.append(row)

    report = {
        "schema": "keeyx.pes18.dt32.body-uniform-candidate-pack.v1",
        "status": "pinned_dt32_body_uniform_source_pack_extracted",
        "source_cpk": {
            "file": cpk_path.name,
            "bytes": cpk_path.stat().st_size,
            "sha256": source_hash,
        },
        "selection": {
            "required_entry_count": len(REQUIRED_PATHS),
            "selected_entry_count": len(rows),
            "contains_all_uniform_edit_dds": True,
            "aggregate_output_bytes": total,
            "uniform_config_reference_audit": reference_audit,
        },
        "entries": rows,
        "interpretation": {
            "purpose": "Inspect PES18 source body, clothing, uniform material and kit-edit texture candidates before composing a match-player asset.",
            "player_identity": "not assigned",
            "match_kit_mapping": "not inferred from file names or numeric suffixes",
            "production_render_approval": False,
        },
    }
    report_path = output_dir / "DT32_BODY_UNIFORM_SOURCE_MANIFEST.json"
    report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cpk", type=Path)
    parser.add_argument("inventory", type=Path)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    report = extract_pack(args.cpk, args.inventory, args.output_dir)
    print(json.dumps({
        "status": report["status"],
        "selected_entry_count": report["selection"]["selected_entry_count"],
        "aggregate_output_bytes": report["selection"]["aggregate_output_bytes"],
        "models": [
            {
                "path": row["path"],
                "vertices": row.get("model_v19", {}).get("vertices"),
                "triangles": row.get("model_v19", {}).get("triangles"),
                "bones": row.get("model_v19", {}).get("bone_count"),
            }
            for row in report["entries"] if row["path"].lower().endswith(".model")
        ],
    }, indent=2))
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
