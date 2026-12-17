# Phase 155 — Additional Static Body / Kit Components

## Result
- Exported additional common FMDL body and clothing components as individual static GLB assets.
- Every exported GLB was reopened with trimesh and geometry counts were compared against the exporter report.
- Added `manifest.phase155.json` with file hashes and geometry totals.

## Validation

| Component | Vertices | Triangles | Round-trip |
|---|---:|---:|---|
| `arm_half` | 1,666 | 2,953 | PASS |
| `arm_cap` | 1,690 | 3,146 | PASS |
| `arm_glove` | 1,742 | 2,953 | PASS |
| `thigh_short` | 2,052 | 3,852 | PASS |
| `thigh_short_classic` | 2,052 | 3,852 | PASS |
| `thigh_middle_classic` | 1,153 | 2,105 | PASS |
| `thigh_long_classic` | 955 | 1,729 | PASS |
| `socks_short` | 1,676 | 2,565 | PASS |
| `socks_middle` | 1,441 | 2,552 | PASS |
| `socks_long` | 1,810 | 3,160 | PASS |
| `socks_noguard` | 1,358 | 2,320 | PASS |
| `spats` | 738 | 1,312 | PASS |
| `spats_classic` | 738 | 1,312 | PASS |
| `pants_out_sub` | 790 | 1,245 | PASS |
| `pants_in_sub` | 804 | 1,258 | PASS |
| `inner` | 1,786 | 3,330 | PASS |
| `tights_short` | 1,020 | 1,856 | PASS |
| `tights_middle` | 1,356 | 2,502 | PASS |
| `tights_long` | 1,950 | 3,656 | PASS |

## Scope and limitations
- These are separate reference meshes, not a complete assembled footballer.
- The exporter preserves source-space coordinates; it does not infer missing transforms.
- GLBs are static: no SKL hierarchy, joints, inverse bind matrices, skinning, or animation.
- FTEX textures and FMDL material/shader references are not decoded or reconstructed.
- No Android renderer integration or APK build was performed. The available build environment has no Android SDK/Gradle executable.

## Next technical gate
Implement and validate the SKL binary layout and transform hierarchy against a known reference; then decode material/FTEX data and create one complete skinned player GLB before wiring it into the native Filament viewer.
