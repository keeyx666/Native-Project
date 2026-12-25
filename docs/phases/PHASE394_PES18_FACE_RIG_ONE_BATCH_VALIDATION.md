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

## Execution evidence

Workflow: PES18 FACE Rig One-Batch Validation.  
Artifact: pes18-face-rig-one-batch-validation.

Measured counts, reference residuals, test results, rest-pose drift, and synthetic deformation measurements will be transcribed from the completed workflow artifact. A pending workflow is not reported as a pass.

## Gate decision

The render hierarchy candidate may be retained for further diagnostic work only when all candidate edges match the immutable reference and the graph resolves without cycles. Production export remains blocked until a version-matched PES18 X360 animation source and a real non-neutral animation deformation are independently validated.
