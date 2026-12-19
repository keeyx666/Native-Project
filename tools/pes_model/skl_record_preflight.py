#!/usr/bin/env python3
"""Read-only preflight for PES SKL record tables.

The observed v11 files use a 12-byte header followed by fixed 56-byte records.
Each record contains an absolute name-string offset, signed parent index, and
12 finite float values. The float payload is retained as raw data; this tool
does not assign matrix order, coordinate convention, local/global semantics,
or bind/inverse-bind meaning.
"""
from __future__ import annotations
import argparse, hashlib, json, math, struct
from pathlib import Path

HEADER = struct.Struct("<4I")
RECORD = struct.Struct("<Ii12f")

def inspect(path: Path, root: Path):
    data = path.read_bytes()
    row = {"file": path.relative_to(root).as_posix(),
           "size_bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()}
    if len(data) < HEADER.size:
        raise ValueError("truncated header")
    header_bytes, count, record_bytes, names_offset = HEADER.unpack_from(data)
    row["header"] = {"header_bytes": header_bytes, "record_count": count,
                     "record_bytes": record_bytes, "names_offset": names_offset}
    if header_bytes != 12:
        raise ValueError(f"unsupported header size {header_bytes}")
    if record_bytes != RECORD.size:
        raise ValueError(f"unsupported record size {record_bytes}")
    expected_names_offset = header_bytes + count * record_bytes
    if names_offset != expected_names_offset or names_offset > len(data):
        raise ValueError("record table/name table boundary mismatch")
    records = []
    errors = []
    for index in range(count):
        offset = header_bytes + index * record_bytes
        name_offset, parent, *values = RECORD.unpack_from(data, offset)
        if name_offset < names_offset or name_offset >= len(data):
            raise ValueError(f"record {index}: name offset out of range")
        end = data.find(bytes((0,)), name_offset)
        if end < 0:
            raise ValueError(f"record {index}: unterminated name")
        try:
            name = data[name_offset:end].decode("ascii")
        except UnicodeDecodeError as exc:
            raise ValueError(f"record {index}: non-ASCII bone name") from exc
        if not name:
            raise ValueError(f"record {index}: empty bone name")
        if not all(math.isfinite(v) for v in values):
            errors.append(f"record {index}: non-finite transform payload")
        if parent < -1 or parent >= count or parent == index:
            errors.append(f"record {index}: invalid parent index {parent}")
        records.append({"index": index, "name": name, "parent": parent,
                        "raw_float_payload": values})
    names = [r["name"] for r in records]
    if len(set(names)) != len(names):
        errors.append("duplicate bone names")
    for start in range(count):
        seen = set()
        current = start
        while current >= 0:
            if current in seen:
                errors.append(f"parent cycle from record {start}")
                break
            seen.add(current)
            current = records[current]["parent"]
    if errors:
        raise ValueError("; ".join(errors[:8]))
    row.update({"records_validated": len(records),
                "unique_names": len(set(names)),
                "root_records": sum(r["parent"] == -1 for r in records),
                "parent_indices_valid": True,
                "parent_chains_acyclic": True,
                "float_payloads_finite": True,
                "records": records})
    return row

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("asset_root", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    root = args.asset_root.resolve()
    files = sorted(root.rglob("*.skl"))
    rows, failures = [], []
    for path in files:
        try:
            rows.append(inspect(path, root))
        except Exception as exc:
            failures.append({"file": path.relative_to(root).as_posix(),
                             "error": str(exc)})
    report = {
        "tool": "KeeyX SKL record-table preflight",
        "scope": "Validates observed 12-byte header, fixed 56-byte record table, absolute name offsets, ASCII names, signed parent indices, acyclic parent chains, and finite 12-float payloads. Does not interpret transform layout/conventions or generate inverse-bind matrices.",
        "skl_total": len(files), "skl_parsed": len(rows),
        "record_total": sum(r["records_validated"] for r in rows),
        "file_errors": failures, "files": rows,
        "gate": {"record_table_layout_validated_for_supplied_files": not failures,
                 "transform_semantics_verified": False,
                 "fmdl_skl_index_equivalence_verified": False,
                 "bind_pose_and_inverse_bind_verified": False,
                 "glb_skin_export_approved": False}
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + chr(10), encoding="utf-8")
    print(json.dumps({k: report[k] for k in
          ("skl_total", "skl_parsed", "record_total", "file_errors")}, indent=2))

if __name__ == "__main__":
    main()
