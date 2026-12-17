# Phase 152 — Static Component GLB Batch

## Completed
- Exported 10 selected FMDL components to separate GLB files.
- Reopened every GLB independently with trimesh and checked geometry counts.
- Added an asset manifest with source paths, file sizes, SHA-256 hashes, and reload counts.
- Assets are staged under `app/src/main/assets/players/fmdl_static_components/`.

## Validation
| Component | Vertices | Triangles | GLB bytes |
|---|---:|---:|---:|
| `eye` | 386 | 736 | 14,252 |
| `hand_r` | 3,666 | 6,286 | 120,760 |
| `arm` | 1,690 | 3,146 | 58,820 |
| `neck` | 814 | 1,460 | 28,620 |
| `thigh_middle` | 1,341 | 2,469 | 46,508 |
| `thigh_long` | 956 | 1,729 | 33,012 |
| `mouth` | 325 | 530 | 11,044 |
| `hand_l` | 3,670 | 6,286 | 120,804 |
| `uniform_pants_001` | 241 | 338 | 7,736 |
| `uniform_shirt_out` | 1,361 | 2,344 | 46,316 |

## Important limitations
- These are separate static component exports, not a complete assembled player.
- Skinning, SKL hierarchy, inverse bind matrices, animation, materials, and FTEX texture decoding are not included.
- The Android appearance preview in this source remains Canvas 2.5D; there is no verified Filament GLB viewer implementation wired into the editor.
- No APK build or device test was run because the Android build toolchain is unavailable in this runtime.

## Next required work
1. Implement and verify SKL parsing, bone hierarchy, bind transforms, and per-mesh bone-group mapping.
2. Decode FTEX and resolve FMDL material/shader references.
3. Assemble a complete player from compatible body/head/limb/kit/boot assets using verified transforms.
4. Export a skinned GLB with joints, weights, inverse bind matrices, and validate deformation.
5. Implement and connect the Android Filament viewer; test drag rotation, appearance changes, and responsive sizing on devices.
