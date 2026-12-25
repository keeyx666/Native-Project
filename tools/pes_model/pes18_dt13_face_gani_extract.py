#!/usr/bin/env python3
"""Extract only three individually hash-pinned original PES18 X360 Face GANI clips."""
from __future__ import annotations
import argparse
import hashlib
import json
from pathlib import Path
from typing import Any

try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
    from .pes18_dt13_animation_extract import (
        EXPECTED_NAME, EXPECTED_SIZE, EXPECTED_SHA256, extract_entry, safe_relative_path
    )
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
    from pes18_dt13_animation_extract import (
        EXPECTED_NAME, EXPECTED_SIZE, EXPECTED_SHA256, extract_entry, safe_relative_path
    )

FACE_GANI_PINS = {
    "common/anime/FoxAnim/Face/Animations/Add/add_eyeblink_single.gani": {
        "size_bytes": 1584,
        "sha256": "d44f8b6d8f69dbc1554aefc9ffcf0459a8b0acaac55254ddba72a78313d5c957",
    },
    "common/anime/FoxAnim/Face/Animations/Add/add_kuti.gani": {
        "size_bytes": 29152,
        "sha256": "319f6193a0f3ba777e437e781818ff6b71707143932a5cec37afa25552702cc3",
    },
    "common/anime/FoxAnim/Face/Animations/Base/head_brwup_grit_eyc.gani": {
        "size_bytes": 5792,
        "sha256": "4717e00b037e19e63b9121563d52f298909ad74cfbae82b6eaec99090c098b85",
    },
}

class FaceGaniExtractError(ValueError):
    """Rejected DT13 source, TOC entry, or decoded Face GANI payload."""

def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()

def select_face_gani_entries(entries: list[dict[str, Any]]) -> dict[str, dict[str, Any]]:
    found = {}
    for row in entries:
        path = safe_relative_path(row.get("path"))
        if path not in FACE_GANI_PINS:
            continue
        if path in found:
            raise FaceGaniExtractError(f"duplicate pinned Face GANI path: {path}")
        pin = FACE_GANI_PINS[path]
        if row.get("file_size") != pin["size_bytes"] or row.get("extract_size") != pin["size_bytes"]:
            raise FaceGaniExtractError(f"{path}: stored/expanded TOC size mismatch")
        found[path] = row
    missing = sorted(set(FACE_GANI_PINS) - set(found))
    if missing:
        raise FaceGaniExtractError(f"missing pinned Face GANI TOC entries: {missing}")
    return found

def write_face_gani(path: str, payload: bytes, output_dir: Path) -> dict[str, Any]:
    pin = FACE_GANI_PINS.get(path)
    if pin is None:
        raise FaceGaniExtractError(f"refusing to export non-pinned Face GANI: {path}")
    actual_hash = sha256(payload)
    if len(payload) != pin["size_bytes"] or actual_hash != pin["sha256"]:
        raise FaceGaniExtractError(f"{path}: decoded payload size/SHA-256 mismatch")
    output_dir.mkdir(parents=True, exist_ok=True)
    target = output_dir / Path(path).name
    target.write_bytes(payload)
    if target.stat().st_size != pin["size_bytes"] or sha256_file(target) != pin["sha256"]:
        raise FaceGaniExtractError(f"{path}: written file failed source re-verification")
    return {"source_path": path, "output_file": target.name,
            "size_bytes": len(payload), "sha256": actual_hash,
            "status": "source_pinned_face_gani_extracted_and_reverified"}

def extract_face_gani(cpk_path: Path, output_dir: Path) -> dict[str, Any]:
    if not cpk_path.is_file() or cpk_path.name != EXPECTED_NAME:
        raise FaceGaniExtractError(f"expected exact direct Release asset {EXPECTED_NAME}")
    if cpk_path.stat().st_size != EXPECTED_SIZE or sha256_file(cpk_path) != EXPECTED_SHA256:
        raise FaceGaniExtractError("DT13 direct Release source size/SHA-256 mismatch")
    inventory = inventory_cpk(cpk_path)
    if not has_usable_cpk_directory(inventory):
        raise FaceGaniExtractError("DT13 CPK directory is not schema-validated")
    header = inventory.get("header_values")
    if not isinstance(header, dict):
        raise FaceGaniExtractError("DT13 CPK header metadata is missing")
    selected = select_face_gani_entries(inventory.get("directory_entries", []))
    extracted = []
    with cpk_path.open("rb") as source:
        for path in sorted(selected):
            payload, evidence = extract_entry(source, cpk_path.stat().st_size, header, selected[path])
            written = write_face_gani(path, payload, output_dir)
            extracted.append({**written, "cpk_entry_evidence": evidence})
    return {
        "format": "keeyx-pes18-dt13-pinned-face-gani-extraction-v1",
        "status": "complete" if len(extracted) == len(FACE_GANI_PINS) else "partial",
        "source": {"filename": EXPECTED_NAME, "release_tag": "leeyx-body-v11",
                   "size_bytes": EXPECTED_SIZE, "sha256": EXPECTED_SHA256},
        "extracted_file_count": len(extracted),
        "files": extracted,
        "semantic_decode_performed": False,
        "production_import_performed": False,
    }

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("cpk", type=Path)
    ap.add_argument("--output-dir", type=Path, required=True)
    ap.add_argument("--output-report", type=Path, required=True)
    args = ap.parse_args()
    try:
        report = extract_face_gani(args.cpk, args.output_dir)
        code = 0 if report["status"] == "complete" else 2
    except Exception as exc:
        report = {"format": "keeyx-pes18-dt13-pinned-face-gani-extraction-v1",
                  "status": "rejected", "error": f"{type(exc).__name__}: {exc}"}
        code = 2
    args.output_report.parent.mkdir(parents=True, exist_ok=True)
    args.output_report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({"status": report.get("status"), "extracted_file_count": report.get("extracted_file_count"),
                      "files": [{"output_file": x["output_file"], "sha256": x["sha256"]} for x in report.get("files", [])],
                      "error": report.get("error")}, indent=2))
    return code

if __name__ == "__main__":
    raise SystemExit(main())
