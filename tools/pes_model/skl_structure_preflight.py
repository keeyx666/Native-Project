#!/usr/bin/env python3
"""Read-only structural observations for PES SKL files; does not decode transforms."""
from __future__ import annotations
import argparse, json, re, struct
from pathlib import Path

NAME_RE = re.compile(rb'(?<![A-Za-z0-9_])(?:sk|dsk|skf|skh)_[A-Za-z0-9_]+')
PRINT_RE = re.compile(rb'[\x20-\x7e]{4,}')

def inspect(path: Path, root: Path):
    data = path.read_bytes()
    if len(data) < 16:
        return {'file': path.relative_to(root).as_posix(), 'size_bytes': len(data), 'status': 'truncated_header'}
    h = struct.unpack_from('<4I', data, 0)
    name_tokens = [x.decode('ascii') for x in NAME_RE.findall(data)]
    # Preserve first occurrence while removing duplicates caused by overlapping text scans.
    names = list(dict.fromkeys(name_tokens))
    strings = [x.decode('ascii', 'replace') for x in PRINT_RE.findall(data)]
    # The 56-byte field and second header word correlate with the apparent named-bone
    # counts in these samples, but are deliberately recorded as candidates only.
    candidate_count = h[1]
    return {
        'file': path.relative_to(root).as_posix(),
        'size_bytes': len(data),
        'header_u32': list(h),
        'header_u32_1_candidate_record_count': candidate_count,
        'header_u32_2_candidate_record_stride_or_header_field': h[2],
        'header_u32_3_candidate_region_length_or_offset': h[3],
        'candidate_record_bytes': candidate_count * h[2],
        'candidate_record_bytes_plus_12': candidate_count * h[2] + 12,
        'named_bone_tokens_found': len(names),
        'named_bone_tokens_sample': names[:24],
        'printable_string_count': len(strings),
        'status': 'observed_only_not_decoded'
    }

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('asset_root', type=Path)
    ap.add_argument('--output', type=Path, required=True)
    args = ap.parse_args()
    root = args.asset_root.resolve()
    files = sorted(root.rglob('*.skl'))
    rows = [inspect(p, root) for p in files]
    report = {
        'tool': 'KeeyX Phase 149 SKL structure preflight',
        'scope': 'read-only header, printable string, and candidate bone-name observations; no record schema, parent hierarchy, matrix, quaternion, bind-pose, or coordinate decoding',
        'skl_total': len(rows),
        'files_observed': sum(r.get('status') == 'observed_only_not_decoded' for r in rows),
        'truncated': sum(r.get('status') == 'truncated_header' for r in rows),
        'files': rows,
        'gate': {
            'skl_record_layout_verified': False,
            'bone_hierarchy_verified': False,
            'bind_transforms_verified': False,
            'fmdl_to_skl_binding_verified': False,
            'single_mesh_glb_export_ready': False,
            'reason': 'No verified binary SKL record specification/parser is present in the project. Public FMDL Viewer documents use of a bundled PES skeleton JSON for animation/body-shape features; its README does not define this SKL binary layout.'
        },
        'reference': 'https://github.com/MFGood/FMDL-Viewer'
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({'skl_total': len(rows), 'observed': report['files_observed'], 'truncated': report['truncated'], 'output': str(args.output)}, indent=2))

if __name__ == '__main__': main()
