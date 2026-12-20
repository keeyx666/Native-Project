# PHASE329 — DT CPK FACE DIF Facial Anchors vs Mesh-0 Bone Palette Set Crosscheck

## Scope

Read-only comparison of the candidate 33-name facial-anchor set from PHASE328 against the actual 33-entry bone group attached to FACE MODEL v19 mesh 0. Both complete samples are checked independently.

- FACE-only; Body Global excluded.
- Original CPK, XML, DIF, MODEL, MTL, and DDS assets remain unchanged.
- Only strictly complete WESYS/MODEL v19 pairs are accepted.
- No production decoder, runtime integration, or GLB export is enabled.

## Samples

The strict paired audit accepts the same two FACE-high samples:

- CPK 068 / player 3214.
- CPK 094 / player 881.

The other 27 FACE-high model streams remain incomplete or unsupported and are rejected. Both accepted models have the same section-5 40-name table and the same mesh-0 palette composition.

## Exact set comparison

The two 33-entry sets are:

| Set | Composition |
|---|---|
| FACE mesh-0 bone palette | 31 section-5 skf facial bones + sk_head + sk_neck |
| DIF facial-anchor candidate | 31 section-5 skf facial bones + skf_eye_r + skf_eye_l |

Comparison result in both complete samples:

| Measure | Result |
|---|---:|
| Mesh-0 palette entries | 33 |
| DIF facial-anchor candidate entries | 33 |
| Shared names | 31 |
| Palette-only names | sk_head, sk_neck |
| DIF-anchor-only names | skf_eye_r, skf_eye_l |
| Same name set | No |

The 31 shared names are exactly the section-5 facial bones beginning with skf_. The two eye anchors are not entries in the model's 40-name section-5 table, while sk_head and sk_neck are not in the candidate DIF anchor set.

## Interpretation

This resolves the earlier 33-count coincidence:

1. Both structures have 33 entries, but they are not the same set.
2. The mesh-0 palette contains head and neck bones in addition to the 31 facial skf bones.
3. The DIF facial-anchor candidate contains right-eye and left-eye anchors in addition to the same 31 facial skf bones.
4. The independently documented eye offsets at 0x150 and 0x160 correspond to DIF repeated-record slots 6 and 7, consistent with the candidate facial-anchor list's right-eye and left-eye positions.
5. The 33 DIF records must not be treated as a direct copy of the mesh-0 bone palette.

The candidate DIF set still depends on the community reference's 32 explicit names and the single omitted skf_cheek_r name identified by set closure. Its exact slot 17 remains unresolved. This phase proves the set distinction, not the complete ordered DIF schema.

## Result

- The two 33-entry sets share exactly the 31 facial skf names.
- Mesh palette-only entries: sk_head and sk_neck.
- DIF anchor-only entries: skf_eye_r and skf_eye_l.
- The previous assumption that equal counts implied a one-to-one palette mapping is rejected.
- The DIF is supported as a separate facial-anchor/position dataset.
- Remaining record order, coordinate space, and transform semantics are not yet proven.

## Gate status

- Mesh-0 palette structure: **CONFIRMED** in 2/2 strict complete samples.
- DIF facial-anchor candidate set: **STRONGLY SUPPORTED** in 2/2 strict complete samples.
- 33-count palette identity: **REJECTED**.
- Eye record slots 6/7: **CROSS-CHECKED** by independent fixed offsets.
- Slot 17 name and complete 33-record order: **UNRESOLVED**.
- Production DIF decoder use: **NOT AUTHORIZED**.
- GLB export: **BLOCKED** pending ordered field mapping, X360 coordinate-space and transform proof, deformation validation, and final material/visual validation.
- Original source assets: **UNCHANGED**.
- PR #3: untouched and unmerged.

## Reproducibility

Added:
- tools/pes_model/dt_cpk_face_dif_anchor_vs_mesh_palette_crosscheck.py
- tools/pes_model/tests/test_dt_cpk_face_dif_anchor_vs_mesh_palette_crosscheck.py
- .github/workflows/face-dif-anchor-mesh-palette-tests.yml

The local read-only comparison of both complete models found the same 31-name intersection and the same two-entry differences. The two synthetic regression tests passed in GitHub Actions workflow run #1 (run ID 50574187991): **success**. The tests validate that equal counts do not imply equal name sets; they do not constitute a runtime deformation test.

## Next gate

Use the candidate facial-anchor order only as a test hypothesis. Prioritize resolving slot 17 and then cross-check selected named anchors against model transform/geometry data without assuming the DIF values are already in model or world space. Preserve big-endian source bytes and keep unverified semantics out of production code.
