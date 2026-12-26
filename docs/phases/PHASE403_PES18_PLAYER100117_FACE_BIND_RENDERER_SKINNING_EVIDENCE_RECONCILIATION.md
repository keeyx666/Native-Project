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

**Correction to the earlier matrix comparison:** the field previously labelled `model_vs_inverse_body_skl_matrix_crosswalk` was produced by a helper that compared the two 12-float arrays directly. It did not invert the BODY matrix. The earlier statement “zero of seven match” and the reported maximum difference 3.24069805 are therefore raw-to-raw comparison results, not a valid test of FACE versus inverse(BODY), and must not be used as evidence against the inverse-reference hypothesis.

A corrected, hash-pinned comparison is now recorded in PHASE404. For each shared name, the BODY 3x3 basis is first checked as a proper orthonormal basis; the BODY 3x4 transform is inverted as `[Rᵀ | -Rᵀt]`; then all 12 values are compared with the same-name FACE type-7 matrix. Both multiplication orders are also checked. **All seven of seven shared pairs fall within a declared maximum-absolute tolerance of 5e-5.** Aggregate element RMS is 3.541786873846409e-6; maximum absolute element difference is 2.2636999347014353e-5; maximum residual across the two identity products is 3.5965740607935004e-5. This strongly supports an inverse-reference-transform correspondence for the seven shared bones. It does not prove that BODY float records are the renderer's evaluated global transforms or establish the full FACE rig bind space.

The BODY SKL record hierarchy explicitly yields `sk_chest → sk_belly`, `sk_neck → sk_chest`, and `sk_head → sk_neck` as `sklParent` edges. The same seven-name comparison shows `dsk_clavicle_l`, `dsk_clavicle_r`, `dsk_neckback`, and `dsk_scm` have no BODY SKL parent (`parent_index=-1`). The candidate PES reference provides separate `renderParent` values for those helpers. **Do not conflate `sklParent` with `renderParent`.** The Face palette still does not include `sk_belly`; its separately pinned BODY SKL record can be used as a parent/transform candidate, but the retail renderer's use of that helper is not independently established.

A second PHASE404 diagnostic computes weighted centroids for all 31 `skf_*` bones in player100117 mesh 0 using the actual vertex positions and skin weights. The inverse FACE matrix translation has same-name centroid RMS 0.01031505611565221, versus 1.5630304321455806 for the raw fourth column. The correct-name pairing is better than all 1,000 deterministic random-name permutations (random minimum RMS 0.030670576880361743). A weighted centroid is only supporting evidence; it is not guaranteed to be the actual joint pivot or animation origin.

A partial cross-file vertex check uses the raw BODY SKL matrices as candidate inputs for shared names, while retaining inverse-FACE candidates for Face-only bones. Exactly 24 vertices in mesh 3 have positive influences exclusively from the seven BODY-SKL-shared bones; their maximum drift is 1.0760946166976648e-5 and RMS drift is 3.890801901453072e-6. Meshes 0–2 and the remaining mesh-3 vertices have at least one Face-only influence, so this small subset is not full-mesh or runtime validation.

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
| Same-name FACE vs inverse(body.skl) matrix correspondence | PASS — candidate 7/7 within 5e-5; see PHASE404 |
| Full engine bind-transform space/global interpretation | OPEN — numeric inverse correspondence is not full bind proof |
| `sk_belly` BODY-SKL `sklParent` and raw matrix source | PASS — separate BODY record; absent from FACE palette |
| `sk_belly` retail renderer parenting / helper evaluation | OPEN |
| `skf_head` to `sk_head` semantic/bind relation | OPEN |
| `NMdriverB` role and binding | OPEN |
| Two Face-only palette bones' animation coverage | OPEN |
| ASK XYZ variants reconciled in 3D | OPEN — three lip X/Y differences retained |
| Renderer parenting independently verified for 100117 | OPEN |
| Full 3D bind transform space, handedness, basis and orientation | OPEN |
| 24 BODY-SKL-only influenced source vertices, cross-file candidate pose | PASS — partial subset only |
| Full actual animated vertex deformation against a retail/runtime reference | NOT VALIDATED |
| Runtime interpolation/timing and renderer parity | NOT VALIDATED |
| Production GLB/APK face rig approval | **NO** |

The next valid evidence target is an independent 100117 render-parent / helper-bone source and a reference pose or runtime capture that permits the MODEL 3x4 matrices to be interpreted in the engine's actual coordinate and transform spaces. Until that is available, do not promote the candidate hierarchy or call production skinning complete.


## Latest-HEAD replay

The same player100117 candidate audit was rerun as workflow #35 / `51799670678` on `a864c275f8b9aad5b0a09c41b984330770909a0e`: **SUCCESS**. Artifact `17853854008` (SHA-256 `4a6bc37f7e0c657395704ae0d59ea9ee5c4493c7157f71f1d2bb1cf3cfb083f8`). The CPU report repeats one audited model, zero rejects, 38 palette matrices, 43 candidate hierarchy nodes, 2,178 vertices and maximum actual weighted rest-pose drift (2.036350689849087 \times 10^{-6}). Production renderer/bind/orientation/runtime gates remain false.


## PHASE404 correction and additional source-level checks

The previous raw/raw comparison label is explicitly withdrawn. The corrected comparison, weighted-centroid diagnostic, BODY-SKL-only vertex subset, and separate `sklParent` / `renderParent` accounting are documented in `PHASE404_PES18_PLAYER100117_BODY_SKL_INVERSE_REFERENCE_AND_CENTROID_CROSSCHECK.md`. The current evidence supports a numerical inverse-reference relationship for seven shared names and a small cross-file vertex subset only. It does not validate the full 38-bone rig, the 31 Face-only parent edges, renderer hierarchy, or runtime deformation.


## PHASE404 verified replay — run #38

Face-Hair workflow #38 / `51804071438` completed **SUCCESS** on `4facbcdae26fcbba014705a4fc8aef39905b4f9f`; 40 tests passed. Artifact `17856166015` (SHA-256 `05422fcd9a4dd69b8bd8094ef7765e9571228acd405ec0bed1959c671c59afce`). The artifact includes the corrected inverse-matrix/centroid JSON and the BODY-SKL-candidate CPU report. It reports 7/7 shared matrices within 5e-5, 31 centroid comparisons, and the 24-vertex BODY-SKL-only subset. This remains a candidate cross-file reference, not renderer/runtime proof.


## PHASE405 common-model cross-reference — run #42

Workflow `51806164850` completed **SUCCESS** with 50 tests and zero rejected common models. The six pinned dt32 common FACE assets expose 46 unique bone names, including `skf_eye_l/r`, `skf_lip_volume`, and `skf_doublechin`. This strengthens format-family matrix evidence but not player100117 renderer parenting; the common-model report explicitly leaves player100117 renderParent and runtime gates false. See PHASE405 for exact per-model overlap and eye helper metrics.
