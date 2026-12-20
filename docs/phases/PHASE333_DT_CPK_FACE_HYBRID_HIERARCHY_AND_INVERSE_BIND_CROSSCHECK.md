# PHASE333 — DT CPK FACE Hybrid Hierarchy and Inverse-Bind Crosscheck

Date: 2026-12-20  
Branch: `main`

## Objective

Continue FACE v19 reconstruction using Body Global as the user-approved hierarchy scaffold, while retaining the FACE-specific 31 facial bones, FACE geometry, local palettes, weights, DIF and textures.

## Sources inspected

- Body Global `body.skl` from PES2018 CPK Inventory CI #44.
  - Source SHA-256: `114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e`
  - 76 records, 56 bytes each, big-endian.
- FACE v19 player 3214 / CPK 068.
  - Decoded MODEL SHA-256: `7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1`
- FACE v19 player 881 / CPK 094.
  - Decoded MODEL SHA-256: `7fda26bc86b63a8c88f515e7b2c56b35068582429eb8d8a3845bc3b76f427f79`
- PES2018 render-parent reference:
  - `the4chancup/pes-fmdl-blender/pes-fmdl/PesSkeletonData.py`
  - The reference explicitly distinguishes `sklParent` from `renderParent`; the two must not be conflated.

## Major matrix result

For the nine names shared between FACE v19 section 5 and Body Global `body.skl`, the FACE section-0 type-7 3x4 matrices match the mathematical inverse of the corresponding Body Global 3x4 transforms.

The comparison was performed by converting each Body Global matrix (B=[R|t]) to (B^{-1}=[R^T|-R^Tt]), then comparing all 12 values with the same-name FACE matrix.

- Matched shared bones: 9 of 9.
- Aggregate element RMS error: `0.0000031293548759658166`.
- Maximum absolute element error: `0.000022636999347014353`.
- The comparison was reproduced on the two complete FACE samples; the shared matrices are identical across those samples.

Per-bone RMS errors:

| Bone | RMS |
|---|---:|
| `sk_chest` | 0.000000206 |
| `sk_neck` | 0.000000235 |
| `sk_head` | 0.000000560 |
| `dsk_clavicle_l` | 0.000000291 |
| `dsk_clavicle_r` | 0.000000332 |
| `dsk_collar_l` | 0.000000161 |
| `dsk_collar_r` | 0.000000548 |
| `dsk_neckback` | 0.000009337 |
| `dsk_scm` | 0.000000165 |

This is strong direct evidence that FACE section-0 matrices are inverse reference-pose transforms for the nine shared joints, and that Body Global `body.skl` supplies the corresponding reference transforms. It is substantially stronger than a name-only crosswalk.

## FACE-specific facial transforms

The 31 `skf_*` matrices were inverted and their translation components compared with the matching facial reference positions in the PES2018 `PesSkeletonData.py` reference:

- Matched facial bones: 31.
- Translation-position RMS distance: `0.007471302349754441`.
- Maximum distance: `0.012457344363472162`.

This supports the same inverse-reference-transform interpretation for the facial matrix set, but the external positions are reference points and do not independently prove every rotation or local transform.

## Hybrid render hierarchy candidate

The PES2018 reference provides explicit `renderParent` entries separately from `sklParent`. This is important because several helper/deformation bones have no SKL parent but do have a render parent.

The candidate mapping includes:

- Body Global support nodes: `sk_belly`, `sk_shoulder_l`, `sk_shoulder_r`.
- Three shared core joints: `sk_chest -> sk_neck -> sk_head`.
- Six shared `dsk_*` support bones using the reference render parents.
- All 31 FACE `skf_*` bones using the PES2018 FACE render-parent table.
- Two parent-only eye anchors, `skf_eye_l` and `skf_eye_r`, referenced by eyelid bones. They are absent from the FACE v19 section-5 table and 40-matrix array; the candidate therefore records their reference positions only and does not invent rotations.

The resulting candidate contains 45 nodes (40 FACE palette bones plus 5 support/helper nodes). All parent references resolve and the graph has no cycles.

Candidate file:
`assets/pes18-x360-model-audit/face-hybrid-render-hierarchy-candidate.json`

Structural test:
`tools/pes_model/tests/test_face_hybrid_render_hierarchy_candidate.py`

The FACE extraction workflow now runs this test.

## Decision

**Hierarchy candidate and inverse-reference matrix convention: strongly supported.** The Body Global scaffold is now used for the exact shared joints, and the FACE-specific parent map comes from the PES2018 render-parent reference rather than guessed anatomy.

**Production GLB remains gated** until the next validation:
1. Build a CPU rest-pose skinning test from FACE geometry, its four local influence lanes, mesh-local bone groups, and the candidate hierarchy.
2. Compose candidate global transforms and compare the resulting rest-pose vertices against the source FACE mesh.
3. Resolve the two translation-only eye helper nodes without inventing rotation, or prove that their omission does not alter the eyelid skinning result.
4. Validate both complete samples and a visual preview before export.

No original CPK, MODEL, SKL, DIF, geometry, or texture bytes were modified. No production GLB or Android integration was created in this phase.


## CPU rest-pose audit implementation

A read-only CPU candidate audit is now implemented at `tools/pes_model/dt_cpk_face_v19_hybrid_cpu_skinning_audit.py`. It:

- decodes each complete FACE v19 MODEL with strict WESYS validation;
- resolves all 40 FACE names and type-7 inverse-reference matrices;
- derives global candidate transforms and local transforms from the 45-node hierarchy;
- checks every active local influence index against its mesh bone group;
- evaluates weighted skinning at the derived rest pose and reports maximum vertex drift.

The workflow invokes this audit on the extracted CPK samples and requires at least two strictly audited models with rest-pose drift below `1e-5`. This is an algebraic consistency gate only; it does not replace independent posed-animation or visual validation.


## CPU rest-pose consistency result — Run #75

[FACE CPK workflow Run #75](https://github.com/keeyx666/Native-Project/actions/runs/50580296638) completed successfully.

- Strictly audited complete FACE samples: 2 (player 3214 and 881).
- Incomplete/unsupported entries retained as rejected: 27.
- Candidate hierarchy parent graph: all references resolve; no cycles.
- CPU weighted rest-pose maximum vertex drift: `4.410836602630752e-07`.
- Required threshold: below `1e-5`.
- Hierarchy structural test: 6/6 passed.
- Existing skin-group and transform-basis audit also passed.

This result confirms the candidate hierarchy and inverse-reference matrices compose consistently with the actual four mesh palettes and vertex influence data in both complete samples. It remains an algebraic rest-pose consistency check; animation deformation and rendered appearance still require a visual trial.

The workflow completed successfully. The candidate remains non-production until the GLB trial is visually inspected and checked for coordinate orientation, materials, and texture bindings.
