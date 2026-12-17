#!/usr/bin/env python3
"""Conservative read-only audit of PES/Fox Engine SKL headers.

The tool records observed header fields and basic bounds only. It deliberately
 does not decode bone records, names, matrices, or transform conventions.
"""
from __future__ import annotations
import argparse, json, struct
from pathlib import Path

HEADER = struct.Struct('<4I')

def inspect(path: Path, root: Path):
    data = path.read_bytes()
    row = {'file': path.relative_to(root).as_posix(), 'size_bytes': len(data)}
    if len(data) < HEADER.size:
        row.update(status='invalid', error='file shorter than 16-byte observed header')
        return row
    f0, f1, f2, f3 = HEADER.unpack_from(data, 0)
    row.update(header_u32_0=f0, header_u32_1=f1, header_u32_2=f2,
               header_u32_3=f3, status='header_observed')
    checks = {
        'header_u32_0_nonzero': f0 > 0,
        'header_u32_1_nonzero': f1 > 0,
        'header_u32_2_within_file': 16 <= f2 <= len(data),
        'header_u32_3_within_file': 16 <= f3 <= len(data),
    }
    row['basic_checks'] = checks
    row['basic_check_failures'] = [k for k, ok in checks.items() if not ok]
    if row['basic_check_failures']:
        row['status'] = 'review_required'
    return row

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('asset_root', type=Path)
    ap.add_argument('--output', type=Path, default=Path('skl_container_audit.json'))
    args = ap.parse_args()
    root = args.asset_root.resolve()
    files = sorted(root.rglob('*.skl'))
    rows = [inspect(p, root) for p in files]
    report = {
        'tool': 'KeeyX conservative SKL container audit',
        'scope': 'read-only observation of the first four little-endian uint32 header fields and conservative bounds checks; no bone-record decoding, name decoding, matrix interpretation, transform conversion, FMDL-to-SKL hierarchy equivalence, or GLB export',
        'skl_total': len(files),
        'header_observed': sum(r['status'] == 'header_observed' for r in rows),
        'review_required': sum(r['status'] == 'review_required' for r in rows),
        'invalid': sum(r['status'] == 'invalid' for r in rows),
        'files': rows,
    }
    args.output.write_text(json.dumps(report, indent=2), encoding='utf-8')
    print(json.dumps({k: report[k] for k in ('skl_total','header_observed','review_required','invalid')}, indent=2))
if __name__ == '__main__':
    main()
