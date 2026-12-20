#!/usr/bin/env python3
"""Read-only count/stride/bounds audit for FACE v19 section-1 target candidates.

This tool reports byte-bounded observations only. It does not assign geometry
semantics or infer a buffer extent from the next pointer.
"""
from __future__ import annotations
import argparse
import hashlib
import json
import math
import struct
import zlib
from collections import Counter
from pathlib import Path

PAYLOAD_SIZE = 188848
BASE_OFFSET = 0x270
SECTION1_HEADER = 0xAF4
SECTION1_RECORDS = 0xB00
SECTION1_COUNT = 4
SECTION1_RECORD_SIZE = 20
EXPECTED_BASE = 0x7F0
STRIDE_CANDIDATES = (2, 4, 8, 12, 16, 20, 24, 28, 32, 40, 48, 56, 64, 80, 84, 96, 112, 128, 144, 152, 160, 176, 192, 208, 212, 224, 240, 256)


def decode_wesys(raw: bytes) -> bytes:
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        raise ValueError("not a byte-zero 16-byte WESYS wrapper")
    compressed_size = int.from_bytes(raw[8:12], "big")
    expected_size = int.from_bytes(raw[12:16], "big")
    if compressed_size != len(raw) - 16:
        raise ValueError("WESYS compressed-size field does not equal bytes after wrapper")
    dec = zlib.decompressobj()
    payload = dec.decompress(raw[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail:
        raise ValueError("WESYS zlib stream is not a strict complete stream")
    if len(payload) != expected_size:
        raise ValueError("WESYS decoded-size mismatch")
    return payload


def _finite_float_count(data: bytes) -> tuple[int, bool]:
    if len(data) % 4:
        return 0, False
    values = struct.unpack(">" + str(len(data) // 4) + "f", data) if data else ()
    return len(values), all(math.isfinite(v) for v in values)


def _span_row(label: str, offset: int, end: int | None) -> dict:
    if end is None:
        return {"label": label, "start": offset, "end_exclusive": None,
                "span_bytes": None, "status": "no_next_target_bound"}
    span = end - offset
    return {
        "label": label, "start": offset, "end_exclusive": end,
        "span_bytes": span, "status": "nearest_target_window_only_not_declared_buffer_extent",
        "exact_stride_candidates": [
            {"stride_bytes": stride, "record_count": span // stride}
            for stride in STRIDE_CANDIDATES if span % stride == 0
        ],
        "float32_element_count_if_whole_window": span // 4 if span % 4 == 0 else None,
        "u16_element_count_if_whole_window": span // 2 if span % 2 == 0 else None,
    }


def inspect_payload(payload: bytes, source: str = "") -> dict:
    if len(payload) != PAYLOAD_SIZE:
        raise ValueError(f"decoded payload size mismatch: expected {PAYLOAD_SIZE}, got {len(payload)}")
    if payload[SECTION1_HEADER:SECTION1_HEADER + 4] != (12).to_bytes(4, "big"):
        raise ValueError("section-1 array marker mismatch")
    count = int.from_bytes(payload[SECTION1_HEADER + 4:SECTION1_HEADER + 8], "big")
    width = int.from_bytes(payload[SECTION1_HEADER + 8:SECTION1_HEADER + 12], "big")
    if (count, width) != (SECTION1_COUNT, SECTION1_RECORD_SIZE):
        raise ValueError(f"section-1 count/record-width mismatch: {count}/{width}")
    if SECTION1_RECORDS + count * width > len(payload):
        raise ValueError("section-1 records exceed decoded payload")
    base = int.from_bytes(payload[BASE_OFFSET:BASE_OFFSET + 4], "big")
    if base != EXPECTED_BASE:
        raise ValueError(f"candidate base mismatch: expected 0x{EXPECTED_BASE:X}, got 0x{base:X}")

    rows = []
    targets = []
    for i in range(count):
        off = SECTION1_RECORDS + i * width
        words = struct.unpack(">5I", payload[off:off + width])
        if words[0] != 1 or words[3] != 0:
            raise ValueError(f"section-1 record {i} invariant mismatch")
        triplet = {"A": base + words[1], "B": base + words[2], "C": base + words[4]}
        for family, target in triplet.items():
            if not (0 <= target < len(payload)):
                raise ValueError(f"record {i} candidate {family} target out of bounds: 0x{target:X}")
            targets.append((target, family, i))
        rows.append({"record_index": i, "raw_words_hex": [f"0x{x:08X}" for x in words],
                     "candidate_targets": {k: f"0x{v:04X}" for k, v in triplet.items()}})

    ordered = sorted(targets)
    windows = []
    for j, (offset, family, record) in enumerate(ordered):
        end = ordered[j + 1][0] if j + 1 < len(ordered) else None
        windows.append(_span_row(f"{family}{record}", offset, end))

    c_offsets = [base + struct.unpack(">5I", payload[SECTION1_RECORDS + i * width:SECTION1_RECORDS + (i + 1) * width])[4]
                 for i in range(count)]
    c_blocks = []
    shifted_ok = True
    for i, start in enumerate(c_offsets):
        end = start + 80
        block = payload[start:end]
        n, finite = _finite_float_count(block)
        in_bounds = start >= 0 and end <= len(payload) and len(block) == 80
        shifted_ok = shifted_ok and in_bounds and n == 20 and finite
        c_blocks.append({"block_index": i, "start": f"0x{start:04X}", "end_exclusive": f"0x{end:04X}",
                         "bytes": len(block), "float32_count": n, "all_finite": finite, "in_bounds": in_bounds})
    c_spans = [c_offsets[i + 1] - (c_offsets[i] + 80) for i in range(3)] + [0x990 - (c_offsets[3] + 80)]


    b1_target = base + struct.unpack(">5I", payload[SECTION1_RECORDS + width:SECTION1_RECORDS + 2 * width])[2]
    b1_pre_header = payload[b1_target:SECTION1_HEADER] if b1_target <= SECTION1_HEADER else b""
    b1_values = list(struct.unpack(">" + str(len(b1_pre_header) // 2) + "H", b1_pre_header)) if len(b1_pre_header) % 2 == 0 else None

    return {
        "source": source,
        "decoded_bytes": len(payload),
        "payload_sha256": hashlib.sha256(payload).hexdigest(),
        "section1": {"header_offset": f"0x{SECTION1_HEADER:04X}", "records_offset": f"0x{SECTION1_RECORDS:04X}",
                     "record_count": count, "record_width": width, "candidate_base_offset": f"0x{BASE_OFFSET:04X}",
                     "candidate_base": f"0x{base:04X}"},
        "records": rows,
        "target_order": [{"label": f"{family}{record}", "offset": f"0x{offset:04X}"}
                         for offset, family, record in ordered],
        "nearest_target_windows": windows,
        "candidate_C_arithmetic": {
            "pointer_offsets": [f"0x{x:04X}" for x in c_offsets],
            "pointer_to_next_pointer_or_A0_gaps": c_spans,
            "observed_gap_pattern": "80-byte windows with inter-window gaps 4,0,0 bytes",
            "alternative_uniform_partition": {
                "start": f"0x{c_offsets[0]:04X}", "stride_bytes": 80, "block_count": 4,
                "float32_values_per_block": 20, "exactly_tiles_to": "0x0990",
                "all_blocks_20_finite_float32_and_in_bounds": shifted_ok,
                "blocks": c_blocks,
                "qualification": "section-1 C pointers define the observed 80-byte window starts; PHASE308 field-1 crosswalk independently anchors C0 at its pointer"
            }
        },
        "candidate_B1_pre_header_view": {"start": f"0x{b1_target:04X}",
                                          "end_exclusive": f"0x{SECTION1_HEADER:04X}",
                                          "bytes_before_section1_header": len(b1_pre_header),
                                          "u16_be_values": b1_values,
                                          "qualification": "bounded only by the immediately following known section-1 header; no vertex count or index-range proof"},
        "root_header_overlap": [{"label": w["label"], "start": f"0x{w['start']:04X}",
                                 "overlap_start": f"0x{max(w['start'], SECTION1_HEADER):04X}",
                                 "overlap_end_exclusive": f"0x{min(w['end_exclusive'] if w['end_exclusive'] is not None else len(payload), SECTION1_HEADER + 12):04X}"}
                                for w in windows
                                if w["start"] < SECTION1_HEADER + 12 and
                                (w["end_exclusive"] is None or w["end_exclusive"] > SECTION1_HEADER)],
        "interpretation_gate": "No unique count/stride, vertex/index semantics, mesh range, or declared buffer extent is established by these pointer windows."
    }


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("root", type=Path, help="root containing extracted FACE model files")
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    rows = []
    for path in sorted(args.root.rglob("face_high_x360.model")):
        row = {"path": str(path)}
        try:
            payload = decode_wesys(path.read_bytes())
            row.update({"status": "audited", "audit": inspect_payload(payload, str(path))})
        except Exception as exc:
            row.update({"status": "not_a_complete_supported_sample", "reason": repr(exc)})
        rows.append(row)
    audited = [r for r in rows if r["status"] == "audited"]
    summaries = {
        "model_file_count": len(rows), "strictly_audited_count": len(audited),
        "not_a_complete_supported_sample_count": len(rows) - len(audited),
        "unique_decoded_payload_hashes": len({r["audit"]["payload_sha256"] for r in audited}),
        "target_layouts_identical": len({json.dumps(r["audit"]["target_order"], sort_keys=True) for r in audited}) <= 1,
        "candidate_C_uniform_partition_pass_count": sum(r["audit"]["candidate_C_arithmetic"]["alternative_uniform_partition"]["all_blocks_20_finite_float32_and_in_bounds"] for r in audited),
        "root_header_overlap_labels": dict(Counter(item["label"] for r in audited for item in r["audit"]["root_header_overlap"])),
        "warning": "Nearest-target windows are not declared buffer extents. No geometry semantics are inferred."
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps({"summary": summaries, "models": rows}, indent=2), encoding="utf-8")
    print(json.dumps(summaries, indent=2))


if __name__ == "__main__":
    main()
