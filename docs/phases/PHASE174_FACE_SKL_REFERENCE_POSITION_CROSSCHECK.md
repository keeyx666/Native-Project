# KeeyX Phase 174 — Body v11 SKL Position Reference Crosscheck

## Scope and method

Compared the actual `face.skl` records from the uploaded Body v11 ZIP with the independently maintained PES reference position table in `the4chancup/pes-fmdl-blender/pes-fmdl/PesSkeletonData.py`.

The SKL parser reads the documented 12-byte header and 56-byte records. For each named bone, it extracts the model-space translation from the 3x4 matrix at float slots 3, 7, and 11. These values are compared by exact bone name with the reference `_positions` table. No index-order assumptions are made.

## Measured anchors

| Bone | SKL translation | Reference position | Maximum axis difference |
|---|---|---|---:|
| `sk_chest` | (0, 1.262773156, 0.013793258) | (0, 1.262773991, 0.013793640) | 0.000000835 |
| `sk_neck` | (0, 1.532054901, 0.033468589) | (0, 1.532055020, 0.033468328) | 0.000000261 |
| `sk_head` | (0, 1.640059948, 0.054332241) | (0, 1.640058041, 0.054330550) | 0.000001907 |
| `skf_jaw` | (-0.000001, 1.636909008, 0.079548262) | (-0.000001, 1.636909008, 0.079548262) | < 0.000000001 |
| `skf_glabella` | (0.000000010, 1.703780055, 0.169666007) | (0.000000010, 1.703780055, 0.169666007) | < 0.000000001 |
| `skf_eye_l` | (0.027999001, 1.696789861, 0.137955695) | (0.027999001, 1.696789861, 0.137955696) | < 0.000000001 |
| `skf_eye_r` | (-0.028001001, 1.696789861, 0.137955695) | (-0.028001001, 1.696789861, 0.137955696) | < 0.000000001 |
| `skf_nose` | (0.000000010, 1.686319947, 0.176345989) | (0.000000010, 1.686319947, 0.176345989) | < 0.000000001 |

## Findings

1. The SKL translation slots (3, 7, 11) for these face skeleton anchors agree with the independent PES reference position table to float precision.
2. The position coordinates are already in the reference table's coordinate convention. The reference Blender importer applies `(x, -z, y)` when converting those coordinates into Blender space; that remapping is a target-space conversion, not a correction to the SKL source translation.
3. The SKL 3x3 rotation block contains non-identity rotations for `sk_chest`, `sk_neck`, `sk_head`, and `skf_jaw`, while some facial point bones are identity-oriented. The reference skeleton position table provides bone endpoints/parent relationships, not a full rotation matrix table. Therefore this position match does not independently validate the SKL rotation convention.
4. The result supports the face.skl identity/name pairing and translation interpretation for these anchors, but does not validate all 49 bones, all model parts, FMDL mesh deformation, or glTF inverse binds.

## Next gate

Compare all 49 `face.skl` names and translations against the complete reference position table, then separately validate the SKL rotation block using at least three non-collinear axes and a known animated pose. Keep render-parent and SKL-parent hierarchies distinct. Do not derive glTF inverse binds from positions alone.

## Integration status

No GLB was generated, no model was integrated into Master League, and no APK or `.Xsave` was modified.
