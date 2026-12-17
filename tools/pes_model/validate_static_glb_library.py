#!/usr/bin/env python3
"""Validate packaged static FMDL component GLBs; does not validate player assembly or skinning."""
import hashlib, json, sys
from pathlib import Path
import trimesh

ROOT = Path(__file__).resolve().parents[2]
ASSET_DIR = ROOT / 'app/src/main/assets/players/fmdl_static_components'
MANIFEST = ASSET_DIR / 'manifest.json'

def main():
    manifest = json.loads(MANIFEST.read_text())
    errors = []
    checked = []
    for item in manifest.get('components', []):
        path = ROOT / item['asset']
        if not path.is_file():
            errors.append(f'missing: {item["asset"]}')
            continue
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        if digest != item['sha256']:
            errors.append(f'hash mismatch: {item["asset"]}')
        try:
            scene = trimesh.load(path, force='scene')
            geoms = list(scene.geometry.values())
            vertices = sum(len(g.vertices) for g in geoms)
            triangles = sum(len(g.faces) for g in geoms)
            if len(geoms) != item['geometry_count'] or vertices != item['vertices'] or triangles != item['triangles']:
                errors.append(f'geometry mismatch: {item["asset"]}')
            checked.append(item['asset'])
        except Exception as exc:
            errors.append(f'GLB load failed: {item["asset"]}: {exc}')
    result = {'manifest_components': len(manifest.get('components', [])), 'checked': len(checked), 'errors': errors, 'status': 'PASS' if not errors and len(checked) == len(manifest.get('components', [])) else 'FAIL'}
    print(json.dumps(result, indent=2))
    return 0 if result['status'] == 'PASS' else 1

if __name__ == '__main__':
    raise SystemExit(main())
