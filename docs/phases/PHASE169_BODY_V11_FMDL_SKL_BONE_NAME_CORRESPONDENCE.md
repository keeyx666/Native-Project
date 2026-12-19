# KeeyX Phase 169 — Body v11 FMDL/SKL Bone-Name Correspondence

## Scope and method

Read-only analysis of the uploaded Body v11 package's 63 FMDL files under `Assets/pes16/model/character/common/` and the five common-folder skeletons: `body.skl`, `face.skl`, `boots.skl`, `hand_l.skl`, and `hand_r.skl`.

For each FMDL, the embedded bone-name table was decoded. For each SKL, the 12-byte header and 56-byte records were decoded and the null-terminated bone names read from their absolute offsets. Candidate correspondence was evaluated by set inclusion: every embedded FMDL bone name must exist in the candidate SKL name set. This is a name-correspondence test, not yet a per-active-vertex-influence proof.

## Measured results

- Common-folder FMDLs inspected: 63.
- FMDLs whose embedded bone-name set is a subset of at least one common SKL: 63.
- FMDLs with one unique SKL candidate by full embedded-name-set inclusion: 42.
- FMDLs with multiple possible SKLs because their names are shared/subsets: 21.
- FMDLs with no candidate by this test: 0.

Unique candidates:
- `face.skl`: 5 FMDLs, including `facial.fmdl`; `facial.fmdl` has 33 embedded names and all 33 are present in `face.skl`.
- `body.skl`: 35 FMDLs.
- `hand_l.skl`: 3 FMDLs.
- `hand_r.skl`: 3 FMDLs.

Ambiguous candidate groups:
- `body.skl` or `face.skl`: 9 FMDLs.
- `body.skl` or `hand_l.skl`: 4 FMDLs.
- `body.skl` or `hand_r.skl`: 4 FMDLs.
- `hand_l.skl` or `body.skl`: counted in the group above.
- `hand_r.skl` or `body.skl`: counted in the group above.

The ambiguous groups are not resolved by this phase. Shared bone-name subsets are not sufficient evidence of the intended skeleton, especially for small accessories or meshes with only a limited set of bones.

## What this proves — and does not prove

This result materially narrows the candidate pairings and verifies that the full embedded bone-name tables for the unique-candidate models can be found in the corresponding SKL name sets.

It does **not** yet prove:
- that every active vertex influence resolves through its mesh-local bone-group slot to the expected SKL record;
- that ambiguous FMDLs use one particular skeleton;
- that the FMDL and SKL bind transforms use an already-confirmed coordinate basis;
- that a render hierarchy can be inferred from SKL parent indices;
- that glTF local transforms and inverse-bind matrices are correct;
- that a skinned GLB deforms correctly in rest and articulated poses.

## Next gate

Extend the parser to emit each skinned mesh's active local influence slots and resolve them through the mesh bone group to FMDL bone names, then compare those used names with each candidate SKL. For ambiguous assets, use package role/context and transform evidence rather than guessing from name overlap.

No GLB was generated, no player asset was assigned to Master League, and no APK or `.Xsave` was modified.
