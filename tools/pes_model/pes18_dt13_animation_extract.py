#!/usr/bin/env python3
"""Bounded direct-Release DT13 animation payload audit (no production import)."""
from __future__ import annotations
import argparse, hashlib, json, zlib
from pathlib import Path, PurePosixPath
from typing import Any
try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
    from .crilayla import extract_cpk_payload
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
    from crilayla import extract_cpk_payload

FORMAT = "keeyx-pes18-dt13-direct-release-animation-payload-audit-v1"
EXPECTED_NAME = "dt13_x36.cpk"
EXPECTED_SIZE = 25_397_832
EXPECTED_SHA256 = "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766"
EXPECTED_EXTENSION_COUNTS = {".gani": 306, ".ask": 9, ".frig": 4, ".mtar": 11}
EXPECTED_FACE_RIG_PAYLOADS = {
    "common/anime/FoxAnim/Face/CharacterAssets/face_anim_skel.ask": {
        "size_bytes": 1827,
        "sha256": "742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad",
    },
    "common/anime/FoxAnim/Face/CharacterAssets/face_render_skel.ask": {
        "size_bytes": 1827,
        "sha256": "81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1",
    },
    "common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig": {
        "size_bytes": 2200,
        "sha256": "d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a",
    },
}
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

def select_face_rig_entries(entries: list[dict[str, Any]]) -> dict[str, dict[str, Any]]:
    """Select only the three pinned Face ASK/FRIG payload paths from the DT13 TOC."""
    found: dict[str, dict[str, Any]] = {}
    for row in entries:
        path = safe_relative_path(row.get("path"))
        if path not in EXPECTED_FACE_RIG_PAYLOADS:
            continue
        if path in found:
            raise Dt13AnimationAuditError(f"duplicate pinned Face rig source path: {path}")
        expected = EXPECTED_FACE_RIG_PAYLOADS[path]
        if row.get("file_size") != expected["size_bytes"] or row.get("extract_size") != expected["size_bytes"]:
            raise Dt13AnimationAuditError(
                f"{path}: pinned CPK stored/expanded size mismatch"
            )
        found[path] = row
    missing = sorted(set(EXPECTED_FACE_RIG_PAYLOADS) - set(found))
    if missing:
        raise Dt13AnimationAuditError(f"missing pinned Face rig source paths: {missing}")
    return found


def write_face_rig_payload(path: str, payload: bytes, output_dir: Path) -> dict[str, Any]:
    """Write a pinned Face ASK/FRIG diagnostic payload only after size/hash validation."""
    expected = EXPECTED_FACE_RIG_PAYLOADS.get(path)
    if expected is None:
        raise Dt13AnimationAuditError(f"refusing to export non-pinned Face rig path: {path}")
    actual_hash = sha256_bytes(payload)
    if len(payload) != expected["size_bytes"] or actual_hash != expected["sha256"]:
        raise Dt13AnimationAuditError(f"{path}: decoded Face rig size/SHA-256 mismatch")
    output_dir.mkdir(parents=True, exist_ok=True)
    filename = PurePosixPath(path).name
    target = output_dir / filename
    target.write_bytes(payload)
    if target.stat().st_size != expected["size_bytes"] or sha256_file(target) != expected["sha256"]:
        raise Dt13AnimationAuditError(f"{path}: written diagnostic payload failed re-verification")
    return {
        "source_path": path,
        "output_file": filename,
        "size_bytes": len(payload),
        "sha256": actual_hash,
        "status": "pinned_payload_extracted_hash_reverified_semantics_not_decoded",
    }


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

def audit_dt13(cpk_path: Path, face_rig_output_dir: Path | None = None) -> dict[str, Any]:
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
    selected_face_rig = select_face_rig_entries(inventory.get("directory_entries", []))
    total_bytes, report_entries = 0, []
    extracted_face_rig_files = []
    gani_family_counts = {"face_player_clip": 0, "hand_animation": 0}
    extensions = {
        suffix: {"path_count": 0, "payload_hash_count": 0, "payload_bytes": 0}
        for suffix in EXPECTED_EXTENSION_COUNTS
    }
    with cpk_path.open("rb") as source:
        for row in selected:
            path = row["path"]
            suffix = PurePosixPath(path).suffix.casefold()
            payload, evidence = extract_entry(source, size, header, row)
            if face_rig_output_dir is not None and path in EXPECTED_FACE_RIG_PAYLOADS:
                extracted_face_rig_files.append(
                    write_face_rig_payload(path, payload, face_rig_output_dir)
                )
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
                lower_path = path.casefold()
                if "/face/animations/" in lower_path:
                    family = "face_player_clip"
                elif "/hand/" in lower_path:
                    family = "hand_animation"
                else:
                    raise Dt13AnimationAuditError(f"unclassified GANI family path: {path}")
                gani_family_counts[family] += 1
                item.update({"asset_family": family, "status": "payload_hash_verified_only", "semantic_decode": False})
            else:
                item.update({"status": "payload_hash_verified_only", "prefix_64_bytes_hex": payload[:64].hex(), "semantic_decode": False})
            report_entries.append(item)
    all_hashes_complete = all(extensions[suffix]["path_count"] == expected and extensions[suffix]["payload_hash_count"] == expected for suffix, expected in EXPECTED_EXTENSION_COUNTS.items())
    expected_gani_families = {"face_player_clip": 181, "hand_animation": 125}
    all_gani_families_classified = gani_family_counts == expected_gani_families
    complete = all_hashes_complete and all_gani_families_classified
    if face_rig_output_dir is not None:
        if {row["source_path"] for row in extracted_face_rig_files} != set(EXPECTED_FACE_RIG_PAYLOADS):
            raise Dt13AnimationAuditError("not all three pinned Face ASK/FRIG payloads were extracted")
    return {
        "format": FORMAT, "status": "complete" if complete else "partial",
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
        "face_rig_payload_extraction": {
            "requested": face_rig_output_dir is not None,
            "expected_file_count": len(EXPECTED_FACE_RIG_PAYLOADS),
            "extracted_file_count": len(extracted_face_rig_files),
            "files": extracted_face_rig_files,
            "semantic_decode_performed": False,
            "production_import_performed": False,
        },
        "total_payload_bytes_read_and_decoded": total_bytes,
        "gani_payload_inventory": {
            "expected_file_count": EXPECTED_EXTENSION_COUNTS[".gani"],
            "payload_hash_verified_count": extensions[".gani"]["payload_hash_count"],
            "family_counts": gani_family_counts, "expected_family_counts": expected_gani_families,
            "structural_decode_performed_by_this_workflow": False,
            "face_rig_mapping_performed_by_this_workflow": False,
        },
        "evidence_gates": {
            "direct_dt13_release_size_and_sha256_verified": True,
            "cpk_toc_schema_validated": True,
            "all_selected_gani_ask_frig_mtar_payload_ranges_bounded": True,
            "all_selected_payload_hashes_recorded": True,
            "all_gani_payload_hashes_recorded": extensions[".gani"]["payload_hash_count"] == EXPECTED_EXTENSION_COUNTS[".gani"],
            "gani_family_counts_match_expected": all_gani_families_classified,
            "gani_ask_frig_semantics_redecoded_by_this_workflow": False,
            "ask_payloads_semantically_decoded": False, "frig_payloads_semantically_decoded": False,
            "mtar_payloads_semantically_decoded": False, "face_rig_and_track_mapping_validated": False,
            "player_face_animation_clip_verified": False, "production_asset_copy_performed": False,
        },
        "entries": report_entries,
        "limitations": [
            "Only the direct dt13_x36.cpk asset from Release leeyx-body-v11 is read.",
            "ASK, FRIG, and MTAR payloads are range-checked and hashed; their semantic layouts are not decoded.",
            "GANI payloads are hash-verified only in this workflow; Phase399 snapshot files carry the Face GANI/ASK/FRIG decode evidence and are tested separately.",
            "Only the three hash-pinned Face ASK/FRIG diagnostic payloads may be exported separately when --extract-face-rig-dir is supplied; this does not decode semantics or import production assets.",
            "No payload binary is copied to Android production assets or an active save.",
            "No RAR, ZIP patch, STFS package, or content archive is read.",
        ],
    }

def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cpk", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--extract-face-rig-dir", type=Path, default=None, help="Export only the three hash-pinned Face ASK/FRIG diagnostic sources.")
    args = parser.parse_args()
    try:
        report = audit_dt13(args.cpk, args.extract_face_rig_dir)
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
        "gani_structural_probe": report.get("gani_payload_inventory"),
        "face_rig_payload_extraction": report.get("face_rig_payload_extraction"), "error": report.get("error"),
    }, ensure_ascii=False))
    return code

if __name__ == "__main__":
    raise SystemExit(main())
