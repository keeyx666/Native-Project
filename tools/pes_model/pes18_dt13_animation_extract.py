#!/usr/bin/env python3
"""Bounded direct-Release DT13 animation payload audit (no production import)."""
from __future__ import annotations
import argparse, hashlib, json, struct, zlib
from pathlib import Path, PurePosixPath
from typing import Any
try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
    from .crilayla import extract_cpk_payload
    from .pes18_x360_gani_probe import GaniProbeError, parse_gani
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
    from crilayla import extract_cpk_payload
    from pes18_x360_gani_probe import GaniProbeError, parse_gani

FORMAT = "keeyx-pes18-dt13-direct-release-animation-payload-audit-v1"
EXPECTED_NAME = "dt13_x36.cpk"
EXPECTED_SIZE = 25_397_832
EXPECTED_SHA256 = "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766"
EXPECTED_EXTENSION_COUNTS = {".gani": 306, ".ask": 9, ".frig": 4, ".mtar": 11}
MAX_ENTRY_BYTES = 4 * 1024 * 1024
MAX_TOTAL_PAYLOAD_BYTES = 32 * 1024 * 1024

class Dt13AnimationAuditError(ValueError):
    """Invalid DT13 source, payload range, or bounded extraction result."""

def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()

def safe_relative_path(value: Any) -> str | None:
    raw = str(value or "").replace("\\", "/")
    path = PurePosixPath(raw)
    if not raw or "\x00" in raw or path.is_absolute() or any(
        part in ("", ".", "..") for part in raw.split("/")
    ):
        return None
    return path.as_posix()

def select_animation_entries(entries: list[dict[str, Any]]) -> list[dict[str, Any]]:
    selected, counts, seen = [], {k: 0 for k in EXPECTED_EXTENSION_COUNTS}, set()
    for row in entries:
        raw_path = str(row.get("path", ""))
        suffix = PurePosixPath(raw_path.replace("\\", "/")).suffix.casefold()
        if suffix not in EXPECTED_EXTENSION_COUNTS:
            continue
        safe_path = safe_relative_path(raw_path)
        if safe_path is None:
            raise Dt13AnimationAuditError(f"unsafe selected payload path: {raw_path!r}")
        key = safe_path.casefold()
        if key in seen:
            raise Dt13AnimationAuditError(f"duplicate selected payload path: {safe_path}")
        seen.add(key)
        counts[suffix] += 1
        selected.append({**row, "path": safe_path})
    if counts != EXPECTED_EXTENSION_COUNTS:
        raise Dt13AnimationAuditError(
            f"DT13 selected path counts changed: expected={EXPECTED_EXTENSION_COUNTS}, actual={counts}"
        )
    return sorted(selected, key=lambda row: row["path"].casefold())

def decode_wesys(data: bytes, *, max_output_size: int = MAX_ENTRY_BYTES):
    if len(data) < 8 or data[3:8] != b"WESYS":
        return data, {"format": "raw", "is_wesys": False}
    if len(data) < 16:
        raise Dt13AnimationAuditError("WESYS wrapper is shorter than its 16-byte header")
    compressed_size = int.from_bytes(data[8:12], "big")
    uncompressed_size = int.from_bytes(data[12:16], "big")
    if compressed_size != len(data) - 16 or uncompressed_size > max_output_size:
        raise Dt13AnimationAuditError("WESYS wrapper length or output bound is invalid")
    if compressed_size == 0 or uncompressed_size == 0:
        raise Dt13AnimationAuditError("WESYS empty-size fields are not supported")
    decoder = zlib.decompressobj()
    try:
        decoded = decoder.decompress(data[16:], uncompressed_size + 1)
        if decoder.unconsumed_tail or len(decoded) > uncompressed_size:
            raise Dt13AnimationAuditError("WESYS output exceeds declared size")
        decoded += decoder.flush()
    except zlib.error as exc:
        raise Dt13AnimationAuditError(f"WESYS zlib stream rejected: {exc}") from exc
    if not decoder.eof or decoder.unused_data or len(decoded) != uncompressed_size:
        raise Dt13AnimationAuditError("WESYS output is truncated or has a size mismatch")
    return decoded, {
        "format": "wesys_zlib", "is_wesys": True,
        "compressed_size": compressed_size, "uncompressed_size": uncompressed_size,
        "zlib_header_hex": data[16:18].hex(),
    }

def extract_entry(source, cpk_size: int, header: dict[str, Any], row: dict[str, Any]):
    content_offset, toc_offset = header.get("ContentOffset"), header.get("TocOffset")
    relative_offset, stored_size, extract_size = (
        row.get("file_offset"), row.get("file_size"), row.get("extract_size")
    )
    if not all(isinstance(v, int) for v in (
        content_offset, toc_offset, relative_offset, stored_size, extract_size
    )):
        raise Dt13AnimationAuditError(f"{row['path']}: non-integer CPK range metadata")
    if not (0 <= content_offset < cpk_size and 0 <= toc_offset < cpk_size):
        raise Dt13AnimationAuditError("DT13 CPK content/TOC offsets are out of bounds")
    if relative_offset < 0 or stored_size <= 0 or extract_size <= 0:
        raise Dt13AnimationAuditError(f"{row['path']}: invalid CPK entry offset/size")
    if stored_size > MAX_ENTRY_BYTES or extract_size > MAX_ENTRY_BYTES:
        raise Dt13AnimationAuditError(f"{row['path']}: entry exceeds 4 MiB bound")
    absolute = min(content_offset, toc_offset) + relative_offset
    data_start = max(content_offset, toc_offset)
    if absolute < data_start or absolute + stored_size > cpk_size:
        raise Dt13AnimationAuditError(f"{row['path']}: stored range is outside CPK content bounds")
    source.seek(absolute)
    stored = source.read(stored_size)
    if len(stored) != stored_size:
        raise Dt13AnimationAuditError(f"{row['path']}: short bounded read")
    cpk_decoded, codec = extract_cpk_payload(
        stored, stored_size=stored_size, extract_size=extract_size,
        max_output_size=MAX_ENTRY_BYTES,
    )
    payload, wesys = decode_wesys(cpk_decoded)
    return payload, {
        "absolute_offset": absolute, "stored_size": stored_size,
        "cpk_extract_size": extract_size, "stored_sha256": sha256_bytes(stored),
        "cpk_decoded_sha256": sha256_bytes(cpk_decoded),
        "payload_sha256": sha256_bytes(payload), "payload_size": len(payload),
        "cpk_codec": codec, "wesys": wesys,
    }

def audit_dt13(cpk_path: Path) -> dict[str, Any]:
    if not cpk_path.is_file() or cpk_path.name != EXPECTED_NAME:
        raise Dt13AnimationAuditError(f"expected a local {EXPECTED_NAME} direct Release asset")
    size = cpk_path.stat().st_size
    if size != EXPECTED_SIZE:
        raise Dt13AnimationAuditError(f"DT13 Release size mismatch: {size} != {EXPECTED_SIZE}")
    source_hash = sha256_file(cpk_path)
    if source_hash != EXPECTED_SHA256:
        raise Dt13AnimationAuditError("DT13 Release SHA-256 mismatch")
    inventory = inventory_cpk(cpk_path)
    if not has_usable_cpk_directory(inventory):
        raise Dt13AnimationAuditError("DT13 CPK TOC is not schema-validated")
    header = inventory.get("header_values")
    if not isinstance(header, dict):
        raise Dt13AnimationAuditError("DT13 CPK header values are missing")
    selected = select_animation_entries(inventory.get("directory_entries", []))
    total_bytes, report_entries, gani_ok, gani_bad = 0, [], 0, 0
    extensions = {
        suffix: {"path_count": 0, "payload_hash_count": 0, "payload_bytes": 0}
        for suffix in EXPECTED_EXTENSION_COUNTS
    }
    with cpk_path.open("rb") as source:
        for row in selected:
            path = row["path"]
            suffix = PurePosixPath(path).suffix.casefold()
            payload, evidence = extract_entry(source, size, header, row)
            total_bytes += len(payload)
            if total_bytes > MAX_TOTAL_PAYLOAD_BYTES:
                raise Dt13AnimationAuditError("total decoded payload exceeded 32 MiB bound")
            extensions[suffix]["path_count"] += 1
            extensions[suffix]["payload_hash_count"] += 1
            extensions[suffix]["payload_bytes"] += len(payload)
            item = {
                "path": path, "extension": suffix, "file_size": row.get("file_size"),
                "extract_size": row.get("extract_size"), **evidence,
            }
            if suffix == ".gani":
                try:
                    parsed = parse_gani(payload, path)
                except (GaniProbeError, ValueError, struct.error) as exc:
                    gani_bad += 1
                    item.update({"status": "rejected", "parse_error": str(exc)[:400]})
                else:
                    gani_ok += 1
                    item.update({
                        "status": "decoded_structural_track_probe",
                        "motion": parsed.get("motion"), "summary": parsed.get("summary"),
                        "track_groups": parsed.get("groups"),
                        "channel_descriptors": [
                            {key: channel.get(key) for key in (
                                "group_index", "track_hash_hex", "channel_index", "type_name",
                                "flags_high_nibble", "value_size", "data_size", "key_count",
                                "last_key_frame",
                            )}
                            for channel in parsed.get("channels", [])
                        ],
                        "scope": parsed.get("scope"),
                    })
            else:
                item.update({
                    "status": "payload_hash_verified_only",
                    "prefix_64_bytes_hex": payload[:64].hex(),
                    "semantic_decode": False,
                })
            report_entries.append(item)
    all_gani = gani_ok == EXPECTED_EXTENSION_COUNTS[".gani"] and gani_bad == 0
    return {
        "format": FORMAT, "status": "complete" if all_gani else "partial",
        "source": {
            "file": cpk_path.name, "release_tag": "leeyx-body-v11",
            "size_bytes": size, "sha256": source_hash,
        },
        "cpk": {
            "status": "schema_validated", "directory_entry_count": inventory.get("directory_entry_count"),
            "content_offset": header.get("ContentOffset"), "toc_offset": header.get("TocOffset"),
            "entry_address_base": min(header["ContentOffset"], header["TocOffset"]),
        },
        "selected_extension_summary": extensions,
        "total_payload_bytes_read_and_decoded": total_bytes,
        "gani_structural_probe": {
            "expected_file_count": EXPECTED_EXTENSION_COUNTS[".gani"],
            "decoded_file_count": gani_ok, "rejected_file_count": gani_bad,
            "track_names_resolved": False, "bone_names_mapped": False,
            "face_rig_mapped": False, "player_face_animation_verified": False,
        },
        "evidence_gates": {
            "direct_dt13_release_size_and_sha256_verified": True,
            "cpk_toc_schema_validated": True,
            "all_selected_gani_ask_frig_mtar_payload_ranges_bounded": True,
            "all_selected_payload_hashes_recorded": True,
            "all_gani_structural_probes_passed": all_gani,
            "ask_payloads_semantically_decoded": False, "frig_payloads_semantically_decoded": False,
            "mtar_payloads_semantically_decoded": False, "face_rig_and_track_mapping_validated": False,
            "player_face_animation_clip_verified": False, "production_asset_copy_performed": False,
        },
        "entries": report_entries,
        "limitations": [
            "Only the direct dt13_x36.cpk asset from Release leeyx-body-v11 is read.",
            "ASK, FRIG, and MTAR payloads are range-checked and hashed; their semantic layouts are not decoded.",
            "GANI track hashes/channel indices are retained but not mapped to rig bones or player-face semantics.",
            "No payload binary is copied to the JSON report, Android production assets, or an active save.",
            "No RAR, ZIP patch, STFS package, or content archive is read.",
        ],
    }

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cpk", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = audit_dt13(args.cpk)
    except Exception as exc:
        report = {
            "format": FORMAT, "status": "rejected", "source": {"file": args.cpk.name},
            "error": f"{type(exc).__name__}: {exc}",
        }
        code = 2
    else:
        code = 0 if report["status"] == "complete" else 2
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report.get("status"), "source": report.get("source"),
        "selected_extension_summary": report.get("selected_extension_summary"),
        "gani_structural_probe": report.get("gani_structural_probe"), "error": report.get("error"),
    }, ensure_ascii=False))
    return code

if __name__ == "__main__":
    raise SystemExit(main())
