#!/usr/bin/env python3
"""Evidence-only PES18 X360 Face GANI stream audit.

Preserves raw packed quaternion fields and records raw vector candidates. It
does not infer quaternion XYZ mapping, translation units, FPS, or a universal
ticks-per-frame value. Static-track flags are honoured exactly.
"""
from __future__ import annotations
import argparse
import collections
import hashlib
import json
import math
import struct
from pathlib import Path


class GaniAuditError(ValueError):
    pass


class BitReader:
    def __init__(self, data: bytes):
        self.data, self.bit = data, 0

    @property
    def remaining(self):
        return len(self.data) * 8 - self.bit

    def read(self, count: int) -> int:
        if count < 0 or self.bit + count > len(self.data) * 8:
            raise GaniAuditError("truncated packed quaternion key")
        value = 0
        for _ in range(count):
            value |= ((self.data[self.bit >> 3] >> (self.bit & 7)) & 1) << _
            self.bit += 1
        return value


def _quat_fields(reader: BitReader, bits: int):
    return {
        "theta_raw": reader.read(bits),
        "axis_y_raw": reader.read(bits),
        "axis_z_raw": reader.read(bits),
        "axis_sign_bits": [reader.read(1), reader.read(1), reader.read(1)],
    }


def _vector(payload: bytes, offset: int, type_id: int, bits: int):
    components = {1: 1, 2: 2, 3: 3, 4: 4, 6: 3}.get(type_id)
    if components is None or bits not in (16, 32):
        raise GaniAuditError(f"unsupported vector type/width {type_id}/{bits}")
    width = bits // 8
    if offset < 0 or offset + components * width > len(payload):
        raise GaniAuditError("truncated vector key")
    values = struct.unpack_from(">" + ("e" if width == 2 else "f") * components, payload, offset)
    if not all(math.isfinite(value) for value in values):
        raise GaniAuditError("non-finite vector sample")
    return tuple(float(value) for value in values)


def _decode_track(channel, payload: bytes, frame_count: int):
    type_id, bits = channel["type"], channel["component_bits"]
    static = bool(channel["unit_flags"] & 0x04)
    count, tick = 0, 0
    first = last = None
    terminal = "static" if static else "payload_end"
    if type_id in (0, 5):
        if bits not in (12, 20):
            raise GaniAuditError(f"unsupported packed quaternion width {bits}")
        reader = BitReader(payload)
        first = last = _quat_fields(reader, bits)
        count = 1
        while not static and reader.remaining >= 8:
            step = reader.read(8)
            if step == 0:
                terminal = "zero_step"
                break
            if reader.remaining < 3 * bits + 3:
                terminal = "partial_key_or_padding"
                break
            last = _quat_fields(reader, bits)
            tick += step
            count += 1
        if not static and reader.remaining < 8 and terminal == "payload_end":
            terminal = "end_or_padding"
        consumed = reader.bit
    elif type_id in (1, 2, 3, 4, 6):
        components = {1: 1, 2: 2, 3: 3, 4: 4, 6: 3}[type_id]
        if bits not in (16, 32):
            raise GaniAuditError(f"unsupported vector component width {bits}")
        key_bytes = components * (bits // 8)
        first = last = _vector(payload, 0, type_id, bits)
        count, pos = 1, key_bytes
        while not static and pos < len(payload):
            step = payload[pos]
            if step == 0:
                terminal = "zero_step"
                pos += 1
                break
            if pos + 1 + key_bytes > len(payload):
                terminal = "partial_key_or_padding"
                break
            last = _vector(payload, pos + 1, type_id, bits)
            tick += step
            count += 1
            pos += 1 + key_bytes
        consumed = pos * 8
        if not static and pos >= len(payload) and terminal == "payload_end":
            terminal = "payload_end"
    else:
        raise GaniAuditError(f"unsupported segment type {type_id}")
    return {
        "key_count": count, "max_tick": tick, "first_raw_value": first,
        "last_raw_value": last, "payload_bytes": len(payload),
        "consumed_bits": consumed, "terminal": terminal, "static": static,
        "clip_frame_count": frame_count,
    }


def parse_gani_bytes(data: bytes, label="<memory>"):
    if len(data) < 0xA0:
        raise GaniAuditError("GANI file is shorter than its minimum header")
    magic, node_offset, declared_size = struct.unpack_from(">III", data, 0)
    if magic != 0x0BFCA2D2:
        raise GaniAuditError(f"unexpected X360 GANI magic 0x{magic:08x}")
    if node_offset < 0x10 or node_offset + 0x70 + 20 > len(data):
        raise GaniAuditError("invalid GANI node/header offset")
    if declared_size != len(data):
        raise GaniAuditError(
            f"declared GANI size {declared_size} does not match physical file {len(data)}"
        )
    motion = node_offset + 0x70
    group_count, channel_count, opaque, frame_count = struct.unpack_from(">II4sI", data, motion)
    if not 0 < group_count <= 4096 or not 0 < channel_count <= 65536:
        raise GaniAuditError("unreasonable GANI group/channel count")
    if not 0 < frame_count <= 10_000_000:
        raise GaniAuditError("unreasonable GANI frame count")
    rate_raw = data[motion + 16:motion + 20]
    table_start, table_end = motion + 20, motion + 20 + group_count * 4
    if table_end > len(data):
        raise GaniAuditError("truncated GANI group-offset table")
    offsets = struct.unpack_from(">" + "I" * group_count, data, table_start)
    groups, channels = [], []
    for group_index, relative in enumerate(offsets):
        start = motion + relative
        if start < table_end or start + 8 > len(data):
            raise GaniAuditError(f"group {group_index}: invalid group offset")
        track_hash = struct.unpack_from(">I", data, start)[0]
        segment_count, unit_flags = data[start + 4], data[start + 5]
        if unit_flags & ~0x07:
            raise GaniAuditError(f"group {group_index}: unknown unit flags 0x{unit_flags:02x}")
        descriptor_start, descriptor_end = start + 8, start + 8 + segment_count * 8
        if descriptor_end > len(data):
            raise GaniAuditError(f"group {group_index}: truncated descriptors")
        groups.append({"index": group_index, "track_hash": track_hash,
                       "segment_count": segment_count, "unit_flags": unit_flags})
        for segment in range(segment_count):
            desc = descriptor_start + segment * 8
            relative_data, channel_index = struct.unpack_from(">Ih", data, desc)
            type_flags, bits = struct.unpack_from(">BB", data, desc + 6)
            next_offset, type_id = type_flags >> 4, type_flags & 0x0F
            if next_offset not in (0, 8):
                raise GaniAuditError(f"channel {channel_index}: unsupported NextEntryOffset {next_offset}")
            if channel_index < 0:
                raise GaniAuditError("negative channel index")
            data_start = desc + relative_data
            if data_start < descriptor_end or data_start >= len(data):
                raise GaniAuditError(f"channel {channel_index}: invalid data offset")
            channels.append({
                "index": channel_index, "group": group_index, "track_hash": track_hash,
                "unit_flags": unit_flags, "next_entry_offset": next_offset,
                "type": type_id, "component_bits": bits, "start": data_start,
            })
    if sum(g["segment_count"] for g in groups) != channel_count or len(channels) != channel_count:
        raise GaniAuditError("group segment counts do not match header channel count")
    if len({c["index"] for c in channels}) != len(channels):
        raise GaniAuditError("duplicate channel index")
    if len({c["start"] for c in channels}) != len(channels):
        raise GaniAuditError("duplicate channel data start")
    ordered = sorted(channels, key=lambda c: c["start"])
    for i, channel in enumerate(ordered):
        end = ordered[i + 1]["start"] if i + 1 < len(ordered) else len(data)
        if end <= channel["start"]:
            raise GaniAuditError("empty or reversed channel payload")
        channel.update(_decode_track(channel, data[channel["start"]:end], frame_count))
    return {
        "label": label, "size_bytes": len(data), "sha256": hashlib.sha256(data).hexdigest(),
        "frame_count": frame_count, "rate_raw_hex": rate_raw.hex(),
        "opaque_header_hex": opaque.hex(), "group_count": group_count,
        "channel_count": channel_count, "groups": groups, "channels": channels,
    }


def audit_face_directory(directory: Path, expected_clips=181):
    files = sorted(directory.rglob("*.gani"))
    if expected_clips is not None and len(files) != expected_clips:
        raise GaniAuditError(f"expected {expected_clips} Face GANI files, found {len(files)}")
    clips = [parse_gani_bytes(p.read_bytes(), p.relative_to(directory).as_posix()) for p in files]
    flags, types, terminals = collections.Counter(), collections.Counter(), collections.Counter()
    rates, opaque = collections.Counter(), collections.Counter()
    overrun = {n: {"channels": 0, "max_extra_ticks": 0} for n in (96, 128, 160)}
    channel_total = raw_keys = static_total = 0
    for clip in clips:
        rates[clip["rate_raw_hex"]] += 1
        opaque[clip["opaque_header_hex"]] += 1
        for group in clip["groups"]:
            flags[group["unit_flags"]] += 1
        for channel in clip["channels"]:
            channel_total += 1
            raw_keys += channel["key_count"]
            static_total += int(channel["static"])
            types[channel["type"]] += 1
            terminals[channel["terminal"]] += 1
            for candidate in overrun:
                extra = channel["max_tick"] - clip["frame_count"] * candidate
                if extra > 0:
                    overrun[candidate]["channels"] += 1
                    overrun[candidate]["max_extra_ticks"] = max(
                        overrun[candidate]["max_extra_ticks"], extra
                    )
    return {
        "format": "keeyx-pes18-x360-phase400-gani-bitstream-audit-v1",
        "status": "raw_track_streams_decoded_transform_semantics_unresolved",
        "clip_count": len(clips), "total_channel_count": channel_total,
        "total_raw_key_count": raw_keys, "static_channel_count": static_total,
        "unit_flag_counts": {f"0x{k:02x}": v for k, v in sorted(flags.items())},
        "segment_type_counts": {str(k): v for k, v in sorted(types.items())},
        "terminal_reason_counts": dict(sorted(terminals.items())),
        "frame_rate_raw_counts": dict(sorted(rates.items())),
        "opaque_header_counts": dict(sorted(opaque.items())),
        "ticks_per_frame_candidates": overrun,
        "timebase_decision": "unresolved; no FPS or ticks-per-frame value is asserted",
        "quaternion_decision": "raw Theta/Y/Z/sign fields retained; XYZ axis mapping and angle convention unresolved",
        "translation_decision": "big-endian vector decode is a raw-value candidate; units/scale unresolved",
        "clips": [{
            "path": c["label"], "sha256": c["sha256"], "frame_count": c["frame_count"],
            "rate_raw_hex": c["rate_raw_hex"], "group_count": c["group_count"],
            "channel_count": c["channel_count"],
            "key_count": sum(x["key_count"] for x in c["channels"]),
        } for c in clips],
        "production_assets_modified": False,
    }


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("input_dir", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    ap.add_argument("--expected-clips", type=int, default=181)
    args = ap.parse_args()
    report = audit_face_directory(args.input_dir, args.expected_clips)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({k: report[k] for k in (
        "status", "clip_count", "total_channel_count", "total_raw_key_count",
        "static_channel_count", "unit_flag_counts", "segment_type_counts",
        "ticks_per_frame_candidates", "timebase_decision", "quaternion_decision"
    )}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
