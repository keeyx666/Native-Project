#!/usr/bin/env python3
"""Strict reader for the WESYS-wrapped PES2018 X360 body.skl sample.

This parser is intentionally an extraction/validation step only. It records the
observed big-endian 12-byte header, 56-byte records, parent indices, names and
12 float payloads. It does not claim that the float payloads are glTF local
transforms or generate inverse-bind matrices.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
import zlib
from pathlib import Path

HEADER = struct.Struct(">III")
RECORD = struct.Struct(">Ii12f")
WESYS_MARKER = b"WESYS"


def decode(path: Path) -> tuple[bytes, bytes]:
    raw = path.read_bytes()
    if len(raw) < 17 or raw[3:8] != WESYS_MARKER:
        raise ValueError("unsupported wrapper: expected WESYS marker at bytes 3..7")
    try:
        payload = zlib.decompress(raw[16:])
    except zlib.error as exc:
        raise ValueError(f"WESYS payload did not pass strict zlib decode: {exc}") from exc
    if not payload:
        raise ValueError("decoded SKL payload is empty")
    return raw, payload


def parse(path: Path) -> dict:
    raw, data = decode(path)
    if len(data) < HEADER.size:
        raise ValueError("decoded payload is shorter than the 12-byte SKL header")

    magic, count, record_size = HEADER.unpack_from(data)
    if magic != 12:
        raise ValueError(f"unexpected big-endian SKL magic: {magic}")
    if count <= 0 or count > 4096:
        raise ValueError(f"bone count outside accepted bounds: {count}")
    if record_size != RECORD.size:
        raise ValueError(f"unsupported SKL record size: {record_size}")
    names_offset = HEADER.size + count * record_size
    if names_offset > len(data):
        raise ValueError("bone record table exceeds decoded payload")

    records = []
    names = set()
    for index in range(count):
        offset = HEADER.size + index * record_size
        name_offset, parent_index, *values = RECORD.unpack_from(data, offset)
        if name_offset < names_offset or name_offset >= len(data):
            raise ValueError(f"record {index}: name offset out of range")
        end = data.find(b"\\0", name_offset)
        if end < 0:
            raise ValueError(f"record {index}: bone name is not null-terminated")
        try:
            name = data[name_offset:end].decode("ascii")
        except UnicodeDecodeError as exc:
            raise ValueError(f"record {index}: bone name is not ASCII") from exc
        if not name or name in names:
            raise ValueError(f"record {index}: empty or duplicate bone name {name!r}")
        if parent_index < -1 or parent_index >= count or parent_index == index:
            raise ValueError(f"record {index}: invalid parent index {parent_index}")
        if not all(math.isfinite(value) for value in values):
            raise ValueError(f"record {index}: non-finite float payload")
        names.add(name)
        records.append({
            "index": index,
            "name": name,
            "parent_index": parent_index,
            "raw_float_payload_12": values,
        })

    for start in range(count):
        seen = set()
        current = start
        while current >= 0:
            if current in seen:
                raise ValueError(f"parent cycle detected from bone index {start}")
            seen.add(current)
            current = records[current]["parent_index"]

    return {
        "format": "keeyx-pes2018-wesys-skl-v1",
        "source_file": path.name,
        "source_size_bytes": len(raw),
        "source_sha256": hashlib.sha256(raw).hexdigest(),
        "decoded_size_bytes": len(data),
        "decoded_sha256": hashlib.sha256(data).hexdigest(),
        "wrapper": "WESYS at bytes 3..7; zlib payload at byte 16",
        "header": {
            "endianness": "big",
            "magic": magic,
            "bone_count": count,
            "record_size_bytes": record_size,
            "names_table_offset": names_offset,
        },
        "validation": {
            "record_count_matches_header": len(records) == count,
            "bone_names_unique": len(names) == count,
            "parent_indices_in_range": True,
            "parent_chains_acyclic": True,
            "float_payloads_finite": True,
            "root_count": sum(r["parent_index"] == -1 for r in records),
        },
        "integration_gate": {
            "hierarchy_records_parsed": True,
            "render_hierarchy_equivalence_verified": False,
            "float_transform_semantics_verified": False,
            "glb_inverse_bind_generation_approved": False,
            "player_identity_mapping_approved": False,
        },
        "records": records,
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("skl", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = parse(args.skl)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2) + "\\n", encoding="utf-8")
    print(json.dumps({
        "source": result["source_file"],
        "bones": result["header"]["bone_count"],
        "roots": result["validation"]["root_count"],
        "output": str(args.output),
        "glb_export_approved": result["integration_gate"]["glb_inverse_bind_generation_approved"],
    }, indent=2))


if __name__ == "__main__":
    main()
