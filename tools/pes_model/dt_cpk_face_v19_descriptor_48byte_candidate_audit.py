#!/usr/bin/env python3
"""Read-only PHASE310 audit of FACE v19 descriptor-linked 48-byte regions.

Incomplete WESYS streams are accepted only for prefix-local observations. They
are never promoted to complete models and cannot validate tail sections.
"""
from __future__ import annotations
import argparse, hashlib, json, math, struct, zlib
from pathlib import Path

WRAPPER_OFFSETS = (0, 4096, 8192)
EXPECTED_DESCRIPTOR = (0x0C, 0x05, 0x04, 0x20, 0x210, 0x22C, 0x248, 0x264)
EXPECTED_RECORDS = (
    (0x07, 0x01, 0x8C0, 0x07, 0x01, 0x8F0, 0x07),
    (0x01, 0x920, 0x07, 0x01, 0x950, 0x07, 0x01),
    (0x980, 0x07, 0x01, 0x9B0, 0x07, 0x01, 0x10),
    (0x01, 0x0C, 0x02, 0x7F0, 0x01, 0x21, 0x10),
)
GROUP_STARTS = (0x8C0, 0x8F0, 0x920, 0x950, 0x980, 0x9B0)
REGION_END = 0x9E0
B1_EXPECTED = (0, 0, 0, 0, 9, 3, 4, 7, 1, 2, 8, 0, 5, 6)


def find_wrapper(raw: bytes) -> int:
    for off in WRAPPER_OFFSETS:
        if off + 16 <= len(raw) and raw[off + 4:off + 8] == b"ESYS":
            return off
    raise ValueError("WESYS wrapper not found at supported prefix offsets")


def inflate_available_prefix(raw: bytes, wrapper_offset: int) -> tuple[bytes, bool, str | None]:
    dec = zlib.decompressobj()
    out = bytearray()
    source = raw[wrapper_offset + 16:]
    error = None
    for pos in range(0, len(source), 4096):
        try:
            out.extend(dec.decompress(source[pos:pos + 4096]))
        except zlib.error as exc:
            error = str(exc)
            break
    if error is None:
        try:
            out.extend(dec.flush())
        except zlib.error as exc:
            error = str(exc)
    return bytes(out), dec.eof, error


def inspect_raw(raw: bytes, source: str = "") -> dict:
    wrapper = find_wrapper(raw)
    declared_compressed = int.from_bytes(raw[wrapper + 8:wrapper + 12], "big")
    declared_decoded = int.from_bytes(raw[wrapper + 12:wrapper + 16], "big")
    actual_compressed = len(raw) - (wrapper + 16)
    prefix, eof, inflate_error = inflate_available_prefix(raw, wrapper)
    row = {
        "source": source,
        "raw_bytes": len(raw),
        "raw_sha256": hashlib.sha256(raw).hexdigest(),
        "wrapper_offset": wrapper,
        "declared_compressed_bytes": declared_compressed,
        "actual_bytes_after_wrapper": actual_compressed,
        "declared_minus_actual_compressed_bytes": declared_compressed - actual_compressed,
        "declared_decoded_bytes": declared_decoded,
        "inflated_prefix_bytes": len(prefix),
        "prefix_sha256": hashlib.sha256(prefix).hexdigest(),
        "zlib_eof": eof,
        "inflate_error": inflate_error,
        "zlib_unused_data_bytes": len(dec.unused_data),
        "zlib_unconsumed_tail_bytes": len(dec.unconsumed_tail),
        "compressed_size_matches_actual": declared_compressed == actual_compressed,
        "model_complete": eof and not dec.unused_data and not dec.unconsumed_tail
            and inflate_error is None and declared_compressed == actual_compressed
            and len(prefix) == declared_decoded,
        "prefix_region_bounded": len(prefix) >= REGION_END,
    }
    if len(prefix) < REGION_END:
        row["status"] = "insufficient_prefix_for_region"
        return row

    descriptor = struct.unpack_from(">8I", prefix, 0x50)
    descriptor_targets = descriptor[4:8]
    records = []
    record_bounds = []
    for target in descriptor_targets:
        record_bounds.append(target >= 0 and target + 28 <= len(prefix))
        records.append(struct.unpack_from(">7I", prefix, target) if record_bounds[-1] else None)

    groups = []
    for start in GROUP_STARTS:
        end = start + 48
        cells = [struct.unpack_from(">4f", prefix, start + i * 16) for i in range(3)]
        norms = [math.sqrt(sum(v * v for v in cell[:3])) for cell in cells]
        groups.append({
            "start": f"0x{start:04X}",
            "end_exclusive": f"0x{end:04X}",
            "bytes": 48,
            "three_16_byte_cells": True,
            "rows_float32_be": [list(cell) for cell in cells],
            "xyz_norms": norms,
            "all_xyz_norms_within_0_002_of_one": all(abs(n - 1.0) < 0.002 for n in norms),
        })

    b1 = struct.unpack_from(">14H", prefix, 0xAD8)
    descriptor_ok = descriptor == EXPECTED_DESCRIPTOR
    records_ok = tuple(tuple(x) if x is not None else None for x in records) == EXPECTED_RECORDS
    row.update({
        "status": "prefix_region_audited",
        "descriptor_words": [f"0x{x:08X}" for x in descriptor],
        "descriptor_matches_observed_v19_directory": descriptor_ok,
        "descriptor_targets": [f"0x{x:04X}" for x in descriptor_targets],
        "descriptor_record_windows_28B_in_prefix": record_bounds,
        "descriptor_records_words": [[f"0x{x:08X}" for x in rec] if rec else None for rec in records],
        "descriptor_records_match_observed_pattern": records_ok,
        "six_48_byte_groups": groups,
        "all_18_xyz_norms_near_one": all(g["all_xyz_norms_within_0_002_of_one"] for g in groups),
        "B1_14_u16_be": list(b1),
        "B1_matches_observed_values": b1 == B1_EXPECTED,
        "region_7F0_to_9E0_bytes": REGION_END - 0x7F0,
        "region_7F0_to_9E0_16_byte_cells": (REGION_END - 0x7F0) // 16,
        "interpretation": "unit-length XYZ triplets in six 48-byte groups; semantic identity is not established",
    })
    return row


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("root", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    rows = []
    for path in sorted(args.root.rglob("face_high_x360.model")):
        try:
            rows.append(inspect_raw(path.read_bytes(), str(path)))
        except Exception as exc:
            rows.append({"source": str(path), "status": "rejected", "reason": repr(exc)})
    audited = [r for r in rows if r.get("status") == "prefix_region_audited"]
    complete = [r for r in audited if r["model_complete"]]
    partial = [r for r in audited if not r["model_complete"]]
    def unique(key):
        return len({json.dumps(r.get(key), sort_keys=True) for r in audited}) <= 1
    norms = [n for r in audited for g in r["six_48_byte_groups"] for n in g["xyz_norms"]]
    summary = {
        "face_high_model_files": len(rows),
        "prefix_region_audited": len(audited),
        "complete_wesys_models_in_audited_set": len(complete),
        "incomplete_but_prefix_region_bounded": len(partial),
        "rejected_or_insufficient_prefix": len(rows) - len(audited),
        "descriptor_directory_identical": unique("descriptor_words"),
        "descriptor_records_identical": unique("descriptor_records_words"),
        "all_six_groups_have_18_unit_xyz_rows": sum(r["all_18_xyz_norms_near_one"] for r in audited),
        "B1_u16_sequence_identical": unique("B1_14_u16_be"),
        "B1_sequence": list(audited[0]["B1_14_u16_be"]) if audited else [],
        "descriptor_targets": audited[0]["descriptor_targets"] if audited else [],
        "xyz_norm_min": min(norms) if norms else None,
        "xyz_norm_max": max(norms) if norms else None,
        "warning": "Only prefix-local regions are compared. Incomplete zlib streams are not complete model samples; no vertex/index/mesh semantics are inferred.",
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps({"summary": summary, "models": rows}, indent=2), encoding="utf-8")
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
