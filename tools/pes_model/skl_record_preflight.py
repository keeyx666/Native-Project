#!/usr/bin/env python3
"""Read-only preflight for PES Fox SKL files.

Format cross-checked against the independent PES reference parser in
The4chancup/unlimited-tool-works (examples/skl.py):
  u32 magic=12, u32 bone_count, u32 record_size=56
  N records: u32 absolute_name_offset, i32 parent_index, 12 x f32
  null-terminated ASCII name table follows the record array.

The 12 floats are row-major 3x4 bind-pose data:
[ r00 r01 r02 tx, r10 r11 r12 ty, r20 r21 r22 tz ].
This tool reports those fields but does not generate glTF transforms or
inverse-bind matrices. SKL parent_index is not interchangeable with a
separate render/Blender hierarchy.
"""
from __future__ import annotations
import argparse, hashlib, json, math, struct
from pathlib import Path

HEADER = struct.Struct("<III")
RECORD = struct.Struct("<Ii12f")

def inspect(path: Path, root: Path):
    data = path.read_bytes()
    row = {"file": path.relative_to(root).as_posix(),
           "size_bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()}
    if len(data) < HEADER.size:
        raise ValueError("truncated header")
    magic, count, record_bytes = HEADER.unpack_from(data)
    names_offset = HEADER.size + count * record_bytes
    row["header"] = {"magic": magic, "bone_count": count,
                     "record_bytes": record_bytes, "names_offset": names_offset}
    if magic != 12:
        raise ValueError(f"unsupported SKL magic {magic}")
    if record_bytes != RECORD.size:
        raise ValueError(f"unsupported record size {record_bytes}")
    if names_offset > len(data):
        raise ValueError("record table extends beyond file")
    records = []
    errors = []
    for index in range(count):
        offset = HEADER.size + index * record_bytes
        name_offset, parent, *values = RECORD.unpack_from(data, offset)
        if name_offset < names_offset or name_offset >= len(data):
            raise ValueError(f"record {index}: name offset out of range")
        end = data.find(b"\\x00", name_offset)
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
        rotation = [values[0:3], values[4:7], values[8:11]]
        translation = [values[3], values[7], values[11]]
        records.append({"index": index, "name": name, "parent_index": parent,
                        "rotation_3x3_row_major": rotation,
                        "translation_model_space": translation,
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
            current = records[current]["parent_index"]
    if errors:
        raise ValueError("; ".join(errors[:8]))
    row.update({"records_validated": len(records),
                "unique_names": len(set(names)),
                "root_records": sum(r["parent_index"] == -1 for r in records),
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
        "scope": "Validates the independent 12-byte header, 56-byte records, absolute name offsets, ASCII names, signed parent indices, acyclic parent chains, and finite row-major 3x4 bind-pose payloads. It does not generate glTF node transforms or inverse-bind matrices.",
        "skl_total": len(files), "skl_parsed": len(rows),
        "record_total": sum(r["records_validated"] for r in rows),
        "file_errors": failures, "files": rows,
        "gate": {"record_table_layout_validated_for_supplied_files": not failures,
                 "matrix34_layout_and_translation_slots_documented": not failures,
                 "render_hierarchy_equivalence_verified": False,
                 "glb_inverse_bind_generation_verified": False,
                 "glb_skin_export_approved": False}
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + chr(10), encoding="utf-8")
    print(json.dumps({k: report[k] for k in
          ("skl_total", "skl_parsed", "record_total", "file_errors", "gate")}, indent=2))

if __name__ == "__main__":
    main()
