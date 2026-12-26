# PHASE394 — PES18 FACE Rig One-Batch Validation

Date: 25 December 2026  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-PES-New  
Scope: read-only analysis and candidate-only CPU validation

## Purpose

Complete the bounded analysis for the already-extracted PES18 X360 player 100013 FACE MODEL. This phase does not repeat the content.rar integrity audit, the 983 child-CPK TOC audit, or the 100013 CPK extraction.

## Pinned sources

- FACE MODEL decoded payload: 194,928 bytes; SHA-256 e30a5f06f374115eb9fb6bd4b4c416a82a2b620ec6cace98b38b683da6b3ceb5.
- Exact dt32 body.skl wrapper SHA-256: 114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae0923847f7ab5cd81a.
- Exact dt32 decoded body.skl SHA-256: e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a.
- PES2018 render-parent reference: the4chancup/pes-fmdl-blender, commit 353ac378daf33de8247d02561b93004bd5a38fdd, Git blob 56da7eebf98716f022848481ac44a4d9ab9c7bfa.

The reference explicitly stores sklParent and renderParent separately and defines the PES2018 FACE render-parent table. It is an external, immutable PES2018 reference implementation; it is not a parent-index table embedded in the X360 MODEL payload. Candidate render-parent edges are accepted only when they match the pinned reference.

## Batch steps

1. Re-parse all 40 FACE bone names and 40 Section 0 type-7 matrices from the pinned MODEL v19 payload.
2. Revalidate the four per-mesh palettes linked through Section 0 and Section 4.
3. Revalidate dt32 body.skl provenance and compare the nine exact shared names/matrix candidates against the 40-entry FACE palette.
4. Parse the pinned PES2018 reference with Python AST literal evaluation only; do not import or execute the external module.
5. Compare all candidate render-parent edges, body.skl support parents, and the two translation-only eye helper positions.
6. Compare inverse FACE matrix translations for all 31 skf joints to pinned reference positions, with 1,000 deterministic random-permutation controls.
7. Run CPU rest-pose consistency and a controlled synthetic 8-degree jaw rotation against actual vertex weights.

## Interpretation safeguards

- Section 0 index lists are mesh influence palettes, not parent links.
- sklParent and renderParent are distinct namespaces and must not be conflated.
- The candidate hierarchy is a PES2018 render-parent candidate; no embedded X360 MODEL parent table has been found.
- FACE inverse-matrix / reference-point correlation supports a transform hypothesis but does not formally prove the X360 runtime matrix convention, coordinate space, or bind/inverse-bind semantic label.
- CPU rest-pose identity is algebraic because global transforms are derived by inverting the embedded FACE matrices; it is not an independent source bind-pose proof.
- The controlled jaw rotation is synthetic. It is not a recovered PES18 animation clip and does not validate game animation channels, keyframes, interpolation, or timing.
- No production GLB, model, APK asset, roster entry, or .Xsave content is generated or modified.

## Measured batch results — SUCCESS

Workflow run: 51753616975  
Workflow commit: c58df272d657e8384db7034455aa264f186158c8  
Artifact ID: 17836215408 (pes18-face-rig-one-batch-validation)

### Model and body.skl crosswalk

- FACE MODEL v19: 194,928 decoded bytes; 11 sections.
- 40 unique FACE names and 40 embedded matrices; all 40 3×3 bases pass the proper-orthonormal check.
- Four mesh palette sizes: 33, 9, 9, and 10.
- Exact dt32 body.skl: 76 validated records.
- Same-name structural overlap: 9/40; 31 FACE deformation names are absent from body.skl.
- All 9 shared matrix pairs pass the bidirectional affine reciprocity test at tolerance 1e-4; maximum identity error 3.5965740607935004e-5.

The nine shared records are sk_chest, sk_neck, sk_head, dsk_clavicle_l, dsk_clavicle_r, dsk_collar_l, dsk_collar_r, dsk_neckback, and dsk_scm.

### Render hierarchy reference crosscheck

- Candidate nodes: 45 total = 40 FACE palette bones + 5 helper nodes.
- Reference parent rows examined: 158.
- Unresolved parents: 0.
- Cycles: 0.
- Candidate parent mismatches against the immutable PES2018 reference: 0.
- Both translation-only eye helper positions match the pinned reference exactly (maximum error 0.0).

This validates the candidate render-parent graph against the pinned PES2018 reference source. It does not establish that the X360 MODEL contains this graph internally; the MODEL sections inspected here do not expose parent indices.

### Facial matrix translation crosscheck

For the 31 skf joints:
- Inverse-matrix translation vs pinned reference start positions: RMS 0.0054012497447890094; maximum error 0.008780093379039462.
- Direct fourth-column translation RMS: 2.7047275376558093.
- 1,000 deterministic random name permutations: median RMS 0.06973002714494708; minimum RMS 0.05388125041849259; 0 permutations matched or beat the correct-name pairing.

This strongly supports the inverse-reference-translation interpretation for the FACE matrices. It does not, by itself, assign the X360 runtime bind/inverse-bind label or prove its multiplication and coordinate-space conventions.

### CPU skinning and controlled pose

- Strictly audited models: 1; rejected models: 0.
- Hierarchy nodes: 45; all candidate parent refs resolved and acyclic.
- Maximum hierarchy composition error: 2.883844834045135e-7.
- Maximum skin-matrix identity error: 1.4784081869834154e-7.
- Vertices evaluated: 2,258 across four meshes.
- Maximum rest-pose vertex drift: 4.410838987389809e-7.
- Controlled synthetic pose: local-X rotation of skf_jaw by 8 degrees.
- Jaw-weight sum: 618.6820585820824.
- Moved vertices: 2,253 / 2,258.
- Maximum vertex displacement: 0.020043074205222947.
- RMS vertex displacement: 0.003982871560769772.
- Synthetic non-neutral deformation: PASS.

The controlled pose confirms the candidate CPU path and actual mesh weights produce a non-zero deformation. It is not a recovered PES18 animation clip, and no animation channels, keyframes, interpolation, or timing have been validated.

### Tests and production gate

- Crosswalk + face-rig reference + existing hierarchy tests: 15/15 passed.
- Workflow result: SUCCESS.
- Production asset approval: false.
- GLB export: blocked.
- Android/APK assets, roster records, player mappings, and .Xsave data: unchanged.

## Execution evidence

Workflow: PES18 FACE Rig One-Batch Validation.  
Artifact: pes18-face-rig-one-batch-validation, ID 17836215408.

## Gate decision

The render hierarchy candidate may be retained for further diagnostic work only when all candidate edges match the immutable reference and the graph resolves without cycles. Production export remains blocked until a version-matched PES18 X360 animation source and a real non-neutral animation deformation are independently validated.
