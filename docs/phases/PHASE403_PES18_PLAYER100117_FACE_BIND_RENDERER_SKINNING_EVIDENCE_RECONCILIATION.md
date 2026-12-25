# PHASE403 — PES2018 player 100117 original FACE bind, hierarchy and skinning evidence

**Status: candidate-only structural and algebraic rest-pose audit completed; production bind/runtime gates remain open.**

## 1. Reproducible source identity

The audit was run on the original CPK-extracted player 100117 Face model:

| Item | Verified value |
|---|---|
| Source path | `sample-face-assets/100117/face_high_x360.model` |
| WESYS wrapper bytes | 131,446 |
| Wrapper SHA-256 | `c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29` |
| Decoded MODEL bytes | 188,720 |
| Decoded MODEL SHA-256 | `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7` |
| MODEL version | 19 |

The linked body skeleton source is `body.skl` (3,246 wrapper bytes, SHA-256 `114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e`; decoded payload 5,240 bytes). It contains 76 bones and its record hierarchy passes the bounded structural audit.

Player ID 100117 is the source CPK directory / PlayerAppearance crosswalk candidate. This audit does not independently identify the visible face as a particular real-world person.

## 2. Actual MODEL geometry, palette and vertex influence evidence

The original MODEL contains 38 palette names and 38 corresponding 3x4 matrix records, four geometry records and four mesh records. All four meshes contain resolved skinning descriptor streams.

| Mesh | Vertices | Triangles | Local bone group | Active weighted bones | Maximum influences / vertex | Weight-sum range |
|---:|---:|---:|---:|---:|---:|---:|
| 0 | 1,374 | 2,690 | 33 | 33 | 4 | 0.9999987781–1.0000001192 |
| 1 | 134 | 104 | 9 | 9 | 4 | 0.9999998957–1.0000000298 |
| 2 | 40 | 46 | 9 | 7 | 4 | 0.9999998510–1.0000001192 |
| 3 | 630 | 1,158 | 8 | 6 | 4 | 0.9999998808–1.0000001267 |
| **Total** | **2,178** | **3,998** | — | **36 unique active bones** | **4** | — |

Every positive-weight local palette index is in range and resolves through the mesh's local bone group to the 38-entry MODEL palette. Every vertex has at least one positive influence; all four lanes are inspected, and all weight sums are within (10^{-4}) of one. The audit records per-mesh active bone sets, slot activity and weight extrema.

These are actual source vertex/weight/index streams, not synthetic geometry. This establishes that the 100117 FACE asset carries usable skinning descriptors and that their local/global indices are structurally resolvable. It does not yet establish which global transforms the retail renderer applies.

## 3. Candidate-only CPU rest-pose evaluation

Workflow **PES18 Face-Hair Rig Correspondence Audit #33**, run `51799006094`, completed successfully on commit `a2c4bdce1c16bbee601ef07ea0d9bacdca20ff35`. Its artifact is `17854191224` (SHA-256 `dfb8848f029698b20aa3e9d5bde4bbbaba0d02d5d0d643bbfb03f5851799d67b`).

The new probe audited one original MODEL and rejected zero. It decoded the 38-entry palette dynamically, retained 43 candidate hierarchy nodes (38 palette bones plus five required helper ancestors), verified the candidate graph is acyclic and composable, and evaluated the actual 2,178 source vertices with their actual weights and indices.

| Candidate-only metric | Result |
|---|---:|
| Hierarchy composition residual | (2.220446049250313 	imes 10^{-16}) |
| Candidate skin-matrix identity residual | (2.220446049250313 	imes 10^{-16}) |
| Maximum weighted vertex rest-pose drift | (2.036350689849087 	imes 10^{-6}) |
| Rejected source models | 0 |

Per-mesh maximum vertex drift: mesh 0 (2.036350689849087 	imes 10^{-6}), mesh 1 (1.775011391202952 	imes 10^{-7}), mesh 2 (2.5317683949310776 	imes 10^{-7}), and mesh 3 (1.999856209522477 	imes 10^{-7}).

**Critical limitation:** this is an algebraic consistency probe, not an independent bind-pose proof. The candidate global transform for a palette bone is constructed by inverting that same MODEL's 3x4 matrix; parent-local transforms are then derived under the candidate hierarchy. Consequently, a near-identity rest-pose result confirms arithmetic, stream parsing and source-index consistency under that candidate, but does not establish that the retail renderer uses those parents, that the matrix is in the assumed transform space, or that animated runtime deformation matches PES2018.

The five helper ancestors are `sk_belly`, `sk_shoulder_l`, `sk_shoulder_r`, `skf_eye_l` and `skf_eye_r`. The hierarchy candidate's evidence sources are other FACE samples (CPK068/player3214 and CPK094/player881), the body.skl reference data, and an external PES render-parent reference. It is not independently recovered from player 100117. The candidate must therefore remain explicitly provisional.

## 4. ASK / FRIG / body.skl reconciliation

The PHASE400 crosswalk verifies 31 DT13 Face animation ASK bones, 32 FRIG units and 59 FRIG channels. It finds:

- 29 exact ASK-name to MODEL palette-name matches;
- two ASK names with no exact MODEL palette name;
- two MODEL palette names with no exact ASK track;
- seven same-name body.skl anchor bones.

Exact name joins retain each FRIG channel index separately from ASK bone index. They are not bind-transform joins. The two Face-only palette entries remain without a proven ASK animation track; `skf_head`/`sk_head` is still only a possible semantic relation and is not counted as an exact name match. `NMdriverB` remains unresolved as a runtime role/binding.

The 76-bone body.skl hierarchy does not contain the entire 38-bone Face palette. Only seven names overlap. In the existing raw numeric comparison of the MODEL matrix payloads with inverse body.skl matrix payloads, zero of seven are exact matches and zero are within (10^{-5}); the largest absolute difference is 3.24069805. The comparison does not prove either payload's matrix layout or transform space, so it is evidence of an unresolved correspondence—not a basis for adjusting or normalizing the matrices.

The body.skl parent table also identifies `sk_belly` as the missing ancestor for `sk_chest`, `sk_neck` and `sk_head` in the Face-palette-only view. This is why the five helper ancestors used by the candidate audit cannot be mistaken for verified 100117 renderer parenting.

## 5. Relationship to PHASE401 and PHASE402

PHASE401 still reports 31 ASK XYZ rest-offset vectors: 28 exact animation/render ASK matches and three lower-lip X/Y differences (`skf_lip_b_l`, `skf_lip_b_r`, `skf_lip_b_c)); each has matching Z. Those are local ASK XYZ offsets, not the missing full 3D bind transforms.

PHASE402's verified run #21 (`51797260442`) checked all 181 Face GANI files and their pinned hashes, 10,679 channel streams, 204,080 decoded keys, and per-clip PHASE399 summary metrics. The half-float parser preserves 9,893 non-finite components across 760 raw bit patterns as JSON `null`, explicit status and exact source-byte/offset provenance. The PHASE399 historical non-finite count remains zero and is retained as an explained raw-evidence delta; no non-finite value is silently changed to zero. Float32 non-finite values without an accepted half-float path remain rejected.

## 6. Gates — explicit current disposition

| Gate | Status |
|---|---|
| Original 100117 MODEL identity and payload hash | PASS |
| 38 MODEL palette names and 38 matrix records | PASS |
| Four source meshes / 2,178 source vertices | PASS |
| Actual weights, local groups and positive indices structurally resolved | PASS |
| Candidate graph acyclic/composable | PASS — candidate only |
| Candidate algebraic rest-pose consistency | PASS — candidate only |
| ASK-to-MODEL exact-name crosswalk | PASS — 29 joins only |
| Full MODEL-to-body.skl bind matrix correspondence | OPEN — raw comparison not matching |
| Missing `sk_belly` ancestor source for the actual player | OPEN |
| `skf_head` to `sk_head` semantic/bind relation | OPEN |
| `NMdriverB` role and binding | OPEN |
| Two Face-only palette bones' animation coverage | OPEN |
| ASK XYZ variants reconciled in 3D | OPEN — three lip X/Y differences retained |
| Renderer parenting independently verified for 100117 | OPEN |
| Full 3D bind transform space, handedness, basis and orientation | OPEN |
| Actual animated vertex deformation against a retail/runtime reference | NOT VALIDATED |
| Runtime interpolation/timing and renderer parity | NOT VALIDATED |
| Production GLB/APK face rig approval | **NO** |

The next valid evidence target is an independent 100117 render-parent / helper-bone source and a reference pose or runtime capture that permits the MODEL 3x4 matrices to be interpreted in the engine's actual coordinate and transform spaces. Until that is available, do not promote the candidate hierarchy or call production skinning complete.


## Latest-HEAD replay

The same player100117 candidate audit was rerun as workflow #35 / `51799670678` on `a864c275f8b9aad5b0a09c41b984330770909a0e`: **SUCCESS**. Artifact `17853854008` (SHA-256 `4a6bc37f7e0c657395704ae0d59ea9ee5c4493c7157f71f1d2bb1cf3cfb083f8`). The CPU report repeats one audited model, zero rejects, 38 palette matrices, 43 candidate hierarchy nodes, 2,178 vertices and maximum actual weighted rest-pose drift (2.036350689849087 \times 10^{-6}). Production renderer/bind/orientation/runtime gates remain false.
