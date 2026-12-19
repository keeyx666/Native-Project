# KeeyX Phase 170 — Active Vertex Influence to SKL Name Mapping

## Scope and method

Read-only analysis of the 63 FMDL files in the Body v11 package's common character folder. The parser reads each FMDL embedded bone-name table, each mesh's bone-group index list, and the per-vertex four-lane weight/index channels. For every nonzero-weight lane it resolves:

`vertex local slot -> mesh bone group entry -> embedded FMDL bone index -> bone name`

The resulting set of actively used bone names is compared with the five common-folder SKL name tables (`body.skl`, `face.skl`, `hand_l.skl`, `hand_r.skl`, `boots.skl`). This is a name-set compatibility test; it is not transform or deformation validation.

## Measured results

- FMDL files inspected: 63.
- Skinned mesh records inspected: 77.
- Every active local influence slot resolved within its mesh bone group: yes.
- Active influence slots outside the mesh bone group: 0.
- FMDLs with exactly one candidate common SKL by active-name inclusion: 46.
- FMDLs with more than one candidate: 17.
- FMDLs with no candidate: 0.

Unique active-name candidates:
- `body.skl`: 35 FMDLs.
- `face.skl`: 5 FMDLs.
- `hand_l.skl`: 3 FMDLs.
- `hand_r.skl`: 3 FMDLs.

Ambiguous active-name candidates:
- `body.skl` or `face.skl`: 9 FMDLs.
- `body.skl` or `hand_l.skl`: 4 FMDLs.
- `body.skl` or `hand_r.skl`: 4 FMDLs.

Examples:
- `facial.fmdl`: 4 skinned meshes, 33 actively used bone names, unique candidate `face.skl`.
- `hand_l.fmdl`: 2 skinned meshes, 24 actively used bone names, unique candidate `hand_l.skl`.
- `hand_r.fmdl`: 2 skinned meshes, 24 actively used bone names, unique candidate `hand_r.skl`.
- `arm.fmdl`: 1 skinned mesh, 18 actively used bone names, unique candidate `body.skl`.
- `glasses_01.fmdl` through `glasses_07.fmdl`: each has one actively used bone name that exists in both `body.skl` and `face.skl`; pairing remains ambiguous by names alone.

## Interpretation

This phase advances beyond embedded-name-set correspondence: it validates every active per-vertex local index through the correct mesh bone group for these 63 common-folder FMDLs, and it identifies candidate SKLs using only bones that actually receive nonzero vertex weights.

The 17 ambiguous assets must not be assigned a skeleton by guesswork. Package role, attachment semantics, transform comparisons, and controlled deformation tests are still needed. The five-SKL candidate set is limited to the common character folder; referee SKLs are outside this phase's candidate set.

## Not yet validated

- FMDL/SKL bind-transform equivalence and coordinate basis.
- Render hierarchy versus SKL parent indices.
- Parent-local glTF node transforms and inverse-bind matrices.
- Rest-pose and articulated-pose deformation parity.
- FTEX pixel decoding, shader/material conversion, and complete visual parity.

No GLB was generated, no player asset was assigned to Master League, and no APK or `.Xsave` file was modified.
