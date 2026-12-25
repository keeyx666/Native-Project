#!/usr/bin/env python3
"""Evidence-only comparison of PES18 X360 Face GANI vector streams.

Uses the bounded PHASE400 descriptor parser. Compares IEEE half/float byte
orders, Fox AnimHalf and candidate key-record layouts. It does not select
runtime semantics or feed values into skinning.
"""
from __future__ import annotations

import argparse
import collections
import hashlib
import json
import math
import struct
import sys
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from tools.pes_model.pes18_x360_phase400_gani_audit import parse_gani_bytes


class VectorAuditError(ValueError):
    pass


def anim_half(word: int) -> float:
    """Fox AnimHalf exponent rebasing; this is not a metre conversion."""
    num = word & 0x7C00
    if num > 0:
        num = ((num + 0x1DC00) << 13) & 0xFFFFFFFF
    num |= ((word & 0x8000) << 16) | ((word & 0x03FF) << 13)
    return struct.unpack("<f", struct.pack("<I", num))[0]


def scalar(data: bytes, offset: int, bits: int, encoding: str) -> float:
    if bits == 16:
        if offset < 0 or offset + 2 > len(data):
            raise VectorAuditError("half component outside bounded payload")
        endian = "big" if encoding.endswith("be") else "little"
        raw = data[offset:offset + 2]
        word = int.from_bytes(raw, endian)
        if encoding.startswith("animhalf"):
            return float(anim_half(word))
        return float(struct.unpack(">e" if endian == "big" else "<e", raw)[0])
    if bits == 32:
        if offset < 0 or offset + 4 > len(data):
            raise VectorAuditError("float component outside bounded payload")
        return float(struct.unpack(">f" if encoding.endswith("be") else "<f",
                                   data[offset:offset + 4])[0])
    raise VectorAuditError(f"unsupported component width {bits}")


def read_vector(data: bytes, offset: int, count: int, bits: int,
                encoding: str) -> tuple[float, ...]:
    width = bits // 8
    if offset < 0 or offset + count * width > len(data):
        raise VectorAuditError("vector key exceeds bounded payload")
    return tuple(scalar(data, offset + i * width, bits, encoding)
                 for i in range(count))


def decode_stream(payload: bytes, *, segment_type: int, bits: int,
                  is_static: bool, frame_count: int, ticks_per_frame: int,
                  encoding: str, layout: str = "tight") -> dict[str, Any]:
    components = {1: 1, 2: 2, 3: 3, 4: 4, 6: 3}.get(segment_type)
    if components is None or bits not in (16, 32):
        raise VectorAuditError("unsupported vector type or width")
    if layout not in ("tight", "pad_before_delta", "pad_after_delta"):
        raise VectorAuditError("unknown key layout")
    width = bits // 8
    key_size = components * width
    keys = [read_vector(payload, 0, components, bits, encoding)]
    key_raw = [payload[:key_size]]
    key_ticks, key_positions = [0], [0]
    pos, tick = key_size, 0
    clip_end = frame_count * ticks_per_frame
    terminal = "static_single_key" if is_static else "payload_end"

    if not is_static:
        while pos < len(payload) and tick < clip_end:
            if layout == "pad_before_delta":
                if pos >= len(payload):
                    terminal = "missing_delta_after_candidate_byte"
                    break
                pos += 1
            if pos >= len(payload):
                terminal = "missing_delta"
                break
            step = payload[pos]
            pos += 1
            if step == 0:
                terminal = "zero_delta_terminal"
                break
            if layout == "pad_after_delta":
                if pos >= len(payload):
                    terminal = "missing_candidate_pad"
                    break
                pos += 1
            if pos + key_size > len(payload):
                terminal = "partial_key_or_padding"
                break
            tick += step
            key_positions.append(pos)
            key_raw.append(payload[pos:pos + key_size])
            key_ticks.append(tick)
            keys.append(read_vector(payload, pos, components, bits, encoding))
            pos += key_size
            if tick > clip_end:
                terminal = "terminal_bracket_after_candidate_clip_end"
                break
            if tick == clip_end:
                terminal = "clip_end_reached"
                break
        else:
            if tick < clip_end:
                terminal = "payload_end_before_candidate_clip_end"

    abs_values = [abs(v) for row in keys for v in row]
    finite_abs = [v for v in abs_values if math.isfinite(v)]
    outliers = []
    for key_index, row in enumerate(keys):
        for component_index, value in enumerate(row):
            if math.isfinite(value) and abs(value) > 100:
                start = component_index * width
                outliers.append({
                    "key_index": key_index, "tick": key_ticks[key_index],
                    "component_index": component_index,
                    "value": value, "raw_hex": key_raw[key_index][start:start + width].hex(),
                    "payload_offset": key_positions[key_index],
                })
    return {
        "key_count": len(keys), "last_tick": tick, "clip_end_tick": clip_end,
        "terminal": terminal, "component_abs_values": abs_values,
        "first_value": list(keys[0]), "last_value": list(keys[-1]),
        "trailing_bytes_after_decode": len(payload) - pos,
        "nonfinite_count": len(abs_values) - len(finite_abs),
        "large_components": outliers,
    }


def summarise(values: list[float]) -> dict[str, Any]:
    finite = sorted(v for v in values if math.isfinite(v))
    if not finite:
        return {"component_count": len(values), "finite_count": 0,
                "nonfinite_count": len(values)}
    def pct(q: float) -> float:
        x = (len(finite) - 1) * q
        lo, hi = math.floor(x), math.ceil(x)
        return finite[lo] if lo == hi else finite[lo] * (hi - x) + finite[hi] * (x - lo)
    return {
        "component_count": len(values), "finite_count": len(finite),
        "nonfinite_count": len(values) - len(finite),
        "abs_median": pct(.50), "abs_p95": pct(.95), "abs_p99": pct(.99),
        "abs_max": finite[-1], "abs_gt_1": sum(v > 1 for v in finite),
        "abs_gt_10": sum(v > 10 for v in finite),
        "abs_gt_100": sum(v > 100 for v in finite),
        "abs_gt_1000": sum(v > 1000 for v in finite),
    }


def channel_payloads(blob: bytes) -> tuple[dict[str, Any], list[dict[str, Any]]]:
    parsed = parse_gani_bytes(blob)
    rows = sorted(parsed["channels"], key=lambda row: row["start"])
    out = []
    for index, row in enumerate(rows):
        end = rows[index + 1]["start"] if index + 1 < len(rows) else len(blob)
        if end <= row["start"]:
            raise VectorAuditError("overlapping or empty channel payload")
        item = dict(row)
        item["payload"] = blob[row["start"]:end]
        out.append(item)
    return parsed, out


def audit(directory: Path, expected_clips: int = 181,
          tpf_candidates: tuple[int, ...] = (96, 128, 160)) -> dict[str, Any]:
    paths = sorted(directory.rglob("*.gani"))
    if expected_clips is not None and len(paths) != expected_clips:
        raise VectorAuditError(f"expected {expected_clips} clips, found {len(paths)}")
    if not tpf_candidates or any(v <= 0 for v in tpf_candidates):
        raise VectorAuditError("ticks-per-frame candidates must be positive")

    encodings = {
        16: ("ieee_half_be", "ieee_half_le", "animhalf_be", "animhalf_le"),
        32: ("float32_be", "float32_le"),
    }
    values: dict[str, list[float]] = collections.defaultdict(list)
    layout_values: dict[str, list[float]] = collections.defaultdict(list)
    layout_keys: collections.Counter[str] = collections.Counter()
    layout_terms = {name: collections.Counter()
                    for name in ("tight", "pad_before_delta", "pad_after_delta")}
    timing = {str(tpf): {"channels": 0, "clips": set(), "max_overshoot_ticks": 0}
              for tpf in tpf_candidates}
    clip_rows, outlier_key_indices, outlier_examples = [], collections.Counter(), []
    vector_channels = errors = 0

    for path in paths:
        blob = path.read_bytes()
        try:
            parsed, channels = channel_payloads(blob)
        except Exception:
            errors += 1
            continue
        clip_row = {
            "path": path.relative_to(directory).as_posix(),
            "sha256": hashlib.sha256(blob).hexdigest(),
            "frame_count": parsed["frame_count"], "vector_channel_count": 0,
        }
        for channel in channels:
            typ, bits = channel["type"], channel["component_bits"]
            if typ not in (1, 2, 3, 4, 6):
                continue
            vector_channels += 1
            clip_row["vector_channel_count"] += 1
            static = bool(channel["unit_flags"] & 0x04)
            for tpf in tpf_candidates:
                result = decode_stream(
                    channel["payload"], segment_type=typ, bits=bits,
                    is_static=static, frame_count=parsed["frame_count"],
                    ticks_per_frame=tpf,
                    encoding="ieee_half_be" if bits == 16 else "float32_be",
                )
                if result["terminal"] == "terminal_bracket_after_candidate_clip_end":
                    rec = timing[str(tpf)]
                    rec["channels"] += 1
                    rec["clips"].add(clip_row["path"])
                    rec["max_overshoot_ticks"] = max(
                        rec["max_overshoot_ticks"], result["last_tick"] - result["clip_end_tick"])

            for encoding in encodings.get(bits, ()):
                result = decode_stream(
                    channel["payload"], segment_type=typ, bits=bits,
                    is_static=static, frame_count=parsed["frame_count"],
                    ticks_per_frame=tpf_candidates[0], encoding=encoding)
                values[encoding].extend(result["component_abs_values"])
                if encoding == "ieee_half_be":
                    for sample in result["large_components"]:
                        outlier_key_indices[sample["key_index"]] += 1
                        if len(outlier_examples) < 100:
                            outlier_examples.append({
                                "clip": clip_row["path"],
                                "channel_index": channel["index"],
                                "segment_type": typ, **sample,
                            })

            if bits == 16:
                for layout in layout_terms:
                    result = decode_stream(
                        channel["payload"], segment_type=typ, bits=bits,
                        is_static=static, frame_count=parsed["frame_count"],
                        ticks_per_frame=tpf_candidates[0],
                        encoding="ieee_half_be", layout=layout)
                    layout_values[layout].extend(result["component_abs_values"])
                    layout_keys[layout] += result["key_count"]
                    layout_terms[layout][result["terminal"]] += 1
        clip_rows.append(clip_row)

    timing_summary = {
        key: {"channels": row["channels"], "clips": len(row["clips"]),
              "max_overshoot_ticks": row["max_overshoot_ticks"]}
        for key, row in timing.items()
    }
    return {
        "format": "keeyx-pes18-x360-phase400-vector-semantics-diagnostic-v2",
        "status": "diagnostic_complete_semantics_unresolved"
                  if errors == 0 and len(clip_rows) == len(paths) else "partial",
        "source_clip_count": len(paths), "decoded_clip_count": len(clip_rows),
        "decode_error_count": errors, "vector_channel_count": vector_channels,
        "timing": {
            "candidate_ticks_per_frame": list(tpf_candidates),
            "terminal_bracket_counts": timing_summary,
            "decision": "unresolved; candidates only; no FPS or interpolation policy selected",
        },
        "vector_encodings": {
            "candidate_summary": {name: summarise(vals)
                                  for name, vals in sorted(values.items())},
            "decision": "unresolved; no byte order, units, or physical scale selected",
            "animhalf_note": "AnimHalf exponent rebasing yields 128x ordinary half for normalized values; not metre scale",
        },
        "record_layout_comparison": {
            name: {
                "decoded_key_count": layout_keys[name],
                "terminal_classifications": dict(sorted(layout_terms[name].items())),
                "component_summary": summarise(layout_values[name]),
            } for name in ("tight", "pad_before_delta", "pad_after_delta")
        },
        "outlier_key_index_counts_ieee_half_be": {
            str(k): v for k, v in sorted(outlier_key_indices.items())},
        "outlier_examples_ieee_half_be": outlier_examples,
        "clips": clip_rows, "production_assets_modified": False,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input_dir", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--expected-clips", type=int, default=181)
    parser.add_argument("--ticks-per-frame", type=int, action="append")
    args = parser.parse_args()
    tpf = tuple(args.ticks_per_frame or (96, 128, 160))
    report = audit(args.input_dir, args.expected_clips, tpf)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n",
                           encoding="utf-8")
    print(json.dumps({
        "status": report["status"], "source_clip_count": report["source_clip_count"],
        "vector_channel_count": report["vector_channel_count"],
        "decode_error_count": report["decode_error_count"], "timing": report["timing"],
        "vector_encodings": report["vector_encodings"]["candidate_summary"],
        "record_layout_comparison": report["record_layout_comparison"],
        "production_assets_modified": report["production_assets_modified"],
    }, indent=2, ensure_ascii=False))
    return 0 if report["status"] == "diagnostic_complete_semantics_unresolved" else 2


if __name__ == "__main__":
    raise SystemExit(main())
