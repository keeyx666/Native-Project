# PHASE205 — BODY V11 UV VALUE RANGE & CHANNEL USAGE VALIDATION

Date: 2026-12-19
Branch: main
Scope: decode actual UV vertex values from Body v11 FMDL buffers and compare paired UV channels. Read-only audit.

## Result

- 79 mesh records inspected.
- 99 UV channel records decoded.
- 0 file/parser errors.
- 0 non-finite UV components found.
- All UV values decoded as IEEE half-floats (FMDL doubleFloat16 format ID 7).
- UV offsets and per-vertex increments were resolved through the mesh format assignment, buffer-offset table, and vertex-format table.
- 20 meshes carry both UV0 and UV1.

The parser cross-check follows the PES FMDL reference implementation: mesh format assignments resolve per-buffer offsets and increments, then UV0/UV1 datum fields are decoded from the vertex buffer. UV datum IDs are 8 and 9 respectively. Reference: the4chancup/pes-fmdl-blender, FmdlFile.py.

## Target family value ranges

| Family | Channel | Components | Min | Max | Outside [0,1] |
|---|---|---:|---:|---:|---:|
| Skin_Occ | UV0 | 45,306 | 0.00747 | 0.99854 | 0 |
| Skin_Montage | UV0 | 2,808 | 0.00202 | 0.99805 | 0 |
| Skin_Montage | UV1 | 2,808 | 0.15198 | 0.85449 | 0 |
| Skin (neck) | UV0 | 1,260 | 0.00000 | 0.99951 | 0 |
| Skin (neck) | UV1 | 1,260 | 0.00000 | 0.99951 | 0 |
| Uniform | UV0 | 12,570 | 0.00521 | 0.99463 | 0 |
| Uniform | UV1 | 12,570 | 0.00623 | 0.98975 | 0 |
| Pants_NB_NC | UV0 | 6,348 | 0.07904 | 0.94971 | 0 |
| Pants_NB_NC | UV1 | 6,348 | 0.00599 | 0.87549 | 0 |
| Blin_NrmUV | UV0 | 17,050 | 0.68945 | 0.97852 | 0 |
| Blin_NrmUV | UV1 | 17,050 | 0.06113 | 0.93701 | 0 |
| Eye | UV0 | 1,544 | -0.00583 | 1.00488 | 16 |
| Eye | UV1 | 1,544 | -0.00583 | 1.00488 | 16 |

All target family values are finite. Small eye UV excursions beyond [0,1] are retained as encoded; do not clamp them automatically.

## Paired UV channel comparison

For 20 meshes with both UV0 and UV1:

- Eye meshes (2): UV0 and UV1 are byte-decoded numerically identical across all sampled components.
- Neck skin mesh (1): UV0 and UV1 are numerically identical.
- Facial montage meshes (2): UV0 and UV1 differ.
- Pants meshes (4): UV0 and UV1 differ materially.
- Socks/uniform meshes (4): UV0 and UV1 differ materially.
- NrmUV tights meshes (6): UV0 and UV1 differ materially.
- Taping accessory mesh (1): UV0 and UV1 differ materially.

This confirms UV1 cannot be discarded or replaced by UV0 globally. Some material families duplicate UV0 into UV1, while others use a distinct second coordinate set.

## Out-of-range UV observations

- Eye family: 16 of 3,088 UV components across UV0+UV1 lie slightly outside [0,1], with min -0.00583 and max 1.00488.
- Shadow mesh: 288 of 1,718 UV0 components lie outside [0,1], with min -0.49585 and max 1.00293. Shadow material shader/technique fields are blank in this FMDL record.
- No non-finite values were found.

Out-of-range coordinates can be intentional for wrapping, atlas padding, or projected sampling. This audit does not assign a shader semantic to those coordinates. Do not normalize or clamp them without shader/runtime evidence.

## Engineering decisions

1. Keep UV0 and UV1 as independent vertex attributes in the importer/runtime.
2. Do not infer UV1 is redundant just because Eye and neck meshes duplicate UV0.
3. Preserve encoded eye and shadow UV values; do not clamp to [0,1].
4. Keep the previously unresolved Skin_Occ Base texture binding unresolved. UV validation does not establish runtime MaterialModifier2 texture selection.
5. No material shader, model, GLB, Android, APK, or .Xsave files were changed.

## Next gate

Trace the exact UV sampling semantics in the matching runtime shader/material configuration for Skin_Montage, Uniform, Pants_NB_NC, and Blin_NrmUV. In parallel, obtain the correct Body v11 runtime MaterialModifier2 source to resolve Skin_Occ Base texture binding. Do not begin final shader implementation until both texture bindings and UV sampling roles are evidenced.
