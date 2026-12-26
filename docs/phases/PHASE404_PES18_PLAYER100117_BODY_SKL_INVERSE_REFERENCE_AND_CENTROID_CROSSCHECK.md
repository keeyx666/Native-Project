# PHASE404 — Player 100117 FACE vs BODY-SKL inverse-reference and weighted-centroid cross-check

**Status: source-hash-pinned cross-file numerical correspondence strongly supported; renderer/bind/runtime production gates remain OPEN.**

## 1. Pinned inputs

This audit uses only the original source artifacts already extracted by the verified PHASE403 workflow.

| Source | Pinned identity |
|---|---|
| Player 100117 face_high_x360.model WESYS wrapper | 131,446 bytes; SHA-256 c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29 |
| Decoded FACE MODEL v19 | 188,720 bytes; SHA-256 a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7 |
| PES2018 BODY body.skl wrapper | 3,246 bytes; SHA-256 114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e |
| Decoded BODY SKL payload | 5,240 bytes; SHA-256 e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a |

The FACE model has 38 unique palette names and 38 type-7 3x4 matrix records. BODY SKL has 76 records. Both source hash checks are mandatory in the automated audit; an unrelated player or a changed body skeleton is rejected.

## 2. Correction of the previous comparison

The PHASE403 JSON field previously named model_vs_inverse_body_skl_matrix_crosswalk was populated by compare_bone_payloads, which compared same-name raw 12-float arrays directly. It did not compute the inverse of BODY SKL matrices. The earlier statement “zero of seven match” and the reported maximum difference 3.24069805 are therefore raw-to-raw comparison results, not a valid test of FACE versus inverse(BODY), and must not be used as evidence against the inverse-reference hypothesis.

That earlier result is retained only as a raw-array comparison. It is withdrawn as evidence against inverse-reference correspondence. The corrected PHASE403 audit code now emits two separately named fields:

- model_vs_body_skl_raw_matrix_crosswalk: direct raw-to-raw numeric comparison;
- model_vs_inverse_body_skl_matrix_crosswalk: FACE type-7 matrix compared to the mathematical inverse of same-name BODY SKL matrix.

The new comparison never silently calls one array an inverse of the other.

## 3. FACE vs inverse(BODY SKL) — seven shared names

For each same-name pair, the BODY 3x3 basis is first checked as a proper orthonormal basis: unit row lengths, mutually orthogonal rows and positive determinant within 1e-4. Only a proper orthonormal BODY basis is inverted with:

    B=[R|t],  B^-1=[R^T|-R^Tt]

The resulting 12 values are compared against the FACE matrix. The audit also computes both F×B and B×F and reports their maximum identity residuals. A maximum absolute component tolerance of 5e-5 is explicit; no matrix is adjusted, rounded or normalized before comparison.

| Shared bone | BODY SKL parent index | Max absolute FACE-vs-inverse(BODY) difference | Element RMS |
|---|---:|---:|---:|
| dsk_clavicle_l | -1 | 6.258487701416016e-7 | 2.912174176177062e-7 |
| dsk_clavicle_r | -1 | 7.152557373046875e-7 | 3.3150782537764994e-7 |
| dsk_neckback | -1 | 2.2636999347014353e-5 | 9.336814659789853e-6 |
| dsk_scm | -1 | 4.156234760454399e-7 | 1.64782103596722e-7 |
| sk_chest | 0 | 4.040807095595511e-7 | 2.0568311195631487e-7 |
| sk_head | 6 | 1.342673954241036e-6 | 5.60462864380251e-7 |
| sk_neck | 3 | 4.5250373315042225e-7 | 2.353497351148768e-7 |

Aggregate element RMS across all 84 compared components is **3.541786873846409e-6**. Maximum absolute difference is **2.2636999347014353e-5**. The maximum residual across both identity-product orders is **3.5965740607935004e-5**. Therefore **7/7 supported shared-name pairs are within 5e-5**.

This is strong numerical evidence that the FACE matrices are inverse-reference-transform counterparts of the same-name BODY SKL matrices for these seven shared bones. It is not proof that BODY SKL raw transforms are the retail renderer's evaluated global matrices or proof of the complete FACE rig bind space, coordinate basis or animation convention.

## 4. BODY SKL hierarchy: sklParent is not renderParent

The pinned BODY SKL record table explicitly gives these parent-index edges:

| Bone | BODY SKL parent (sklParent) |
|---|---|
| sk_chest | sk_belly |
| sk_neck | sk_chest |
| sk_head | sk_neck |
| dsk_clavicle_l | none (parent_index=-1) |
| dsk_clavicle_r | none (parent_index=-1) |
| dsk_neckback | none (parent_index=-1) |
| dsk_scm | none (parent_index=-1) |

The public PES2018 render-parent reference has separate renderParent values for deformation/helper bones. This audit records the two sources independently. It does not copy a BODY sklParent edge into a renderer graph.

The FACE palette itself still does not contain sk_belly; BODY SKL supplies a separately hash-pinned record and parent link. This makes sk_belly available as a source-backed candidate helper input, but not proof of the exact retail renderer's parent evaluation. The 31 facial skf_* parent links remain based on the external render-parent reference until an independent player100117 source/runtime hierarchy is found.

## 5. Actual FACE weighted-centroid diagnostic

Using the actual player100117 mesh-0 positions, four weight lanes, local bone indices, 33-entry local group and global section-5 palette, the audit calculates weighted centroids for 31 skf_* names.

| Diagnostic | RMS distance |
|---|---:|
| Inverse FACE-matrix translation vs same-name weighted centroid | **0.01031505611565221** |
| Raw FACE matrix fourth column vs same-name weighted centroid | **1.5630304321455806** |

The correct-name inverse-translation pairing was compared with 1,000 deterministic random-name permutations (seed 2026). None was as good as or better than the correct pairing; random-permutation minimum RMS was 0.030670576880361743, median RMS 0.03805091386281642.

This supports the inverse-matrix translation convention and the importance of the same-name pairing. A weighted centroid is not guaranteed to be a joint pivot, animation origin or reference marker. It does not independently prove the matrix's transform space.

## 6. Partial source-vertex cross-file candidate check

The CPU skinning probe now accepts the pinned BODY SKL report. For the seven shared names, it uses the raw BODY SKL matrix values as independent cross-file candidate inputs; it continues to use an inverse-FACE candidate for Face-only palette bones. It does not claim that the BODY floats have proven engine-global semantics.

Among the 2,178 actual 100117 vertices, exactly **24 vertices in mesh 3 (630 vertices total)** have positive influences exclusively from the seven BODY-SKL-shared bones. Under the BODY-SKL matrix candidate and FACE matrices:

- body-only influence vertices: 24;
- maximum weighted vertex drift: 1.0760946166976648e-5;
- RMS weighted vertex drift: 3.890801901453072e-6.

There are no such vertices in meshes 0, 1 or 2. The other 606 mesh-3 vertices and all vertices in meshes 0–2 use at least one Face-only bone. This partial subset is a useful cross-file numerical test, but it is not full-model deformation validation.

## 7. Gates and interpretation

| Gate | Status |
|---|---|
| Original player100117 FACE source identity / hash | PASS |
| Pinned 76-record BODY SKL source identity / hash | PASS |
| Seven same-name FACE vs inverse(BODY SKL) pairs | PASS — candidate correspondence, 7/7 within 5e-5 |
| Two-sided matrix product residuals recorded | PASS — numerical evidence |
| BODY SKL sklParent edges for core chain | PASS — sk_belly → sk_chest → sk_neck → sk_head |
| 31 inverse-translation / actual weighted-centroid comparisons | PASS — supporting diagnostic only |
| 24 BODY-SKL-only influenced source vertices | PASS — partial cross-file candidate check |
| BODY SKL floats proven to be renderer global transforms | OPEN |
| FACE-only 31 skf_* parent links independently recovered for 100117 | OPEN |
| sklParent to retail renderParent equivalence | OPEN |
| Full 38-bone bind-transform space and coordinate orientation | OPEN |
| Full-mesh independently posed deformation | NOT VALIDATED |
| Runtime animation, interpolation and renderer parity | NOT VALIDATED |
| Production GLB/APK approval | **NO** |

**Decision:** the earlier raw/raw label has been corrected. Seven shared matrices now have strong numerical inverse-reference correspondence, and a small source-vertex subset was checked using cross-file BODY SKL inputs. This is not a production bind or runtime skinning proof. Keep all production gates closed until independent FACE-only renderer hierarchy, full transform-space semantics and actual runtime deformation are validated.


## Verified CI replay — PHASE403/404 run #38

Workflow `51804071438` completed **SUCCESS** on `4facbcdae26fcbba014705a4fc8aef39905b4f9f`; its 40 parser/audit tests, pinned source extraction, 100117 crosswalk, inverse(BODY SKL) comparison, weighted centroid analysis, BODY-SKL-only vertex subset and candidate CPU probe all passed. Artifact `17856166015` (SHA-256 `05422fcd9a4dd69b8bd8094ef7765e9571228acd405ec0bed1959c671c59afce`) was downloaded and inspected. The JSON confirms 7/7 inverse matrix pairs, 31 weighted centroids, 24 source vertices in the BODY-SKL-only influence subset and maximum subset drift (1.0760946166976648\times10^{-5}).


## PHASE405 format-family corroboration — run #42

The six pinned dt32 common FACE models all parsed. Their `headHi` and `neckHi` records corroborate same-name player100117 matrices and the inverse BODY-SKL reference convention for shared names. Common `eye`/ `eye_new` models also contain `skf_eye_l/r` matrices whose inverse translations closely match external candidate reference positions. These assets are not player100117-owned, do not prove the models are attached to that player and do not provide player-specific renderer parents. Details and all gate dispositions are in PHASE405.
