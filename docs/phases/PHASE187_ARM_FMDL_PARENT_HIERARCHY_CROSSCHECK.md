# KeeyX Phase 187 — arm.fmdl Embedded Parent vs body.skl Parent Semantics

## Scope

Compared all 20 embedded FMDL bone records in `common/arm.fmdl` with their unique name-matched records in `common/body.skl`. This specifically tests whether FMDL parent indices can be copied directly into a GLB joint hierarchy.

## Findings

- All 20 FMDL bone names resolve to one unique `body.skl` record (Phase 186).
- The six articulated FMDL chain bones use a compact FMDL-local parent chain:
  - `sk_forearm_r` → FMDL parent index 1 (`sk_upperarm_r`)
  - `sk_hand_r` → FMDL parent index 2 (`sk_forearm_r`)
  - `sk_forearm_l` → FMDL parent index 4 (`sk_upperarm_l`)
  - `sk_hand_l` → FMDL parent index 5 (`sk_forearm_l`)
- The corresponding SKL parent indices are global skeleton indices:
  - `sk_upperarm_r` → SKL index 8 (`sk_shoulder_r`)
  - `sk_forearm_r` → SKL index 13 (`sk_upperarm_r`)
  - `sk_hand_r` → SKL index 14 (`sk_forearm_r`)
  - `sk_upperarm_l` → SKL index 7 (`sk_shoulder_l`)
  - `sk_forearm_l` → SKL index 12 (`sk_upperarm_l`)
  - `sk_hand_l` → SKL index 15 (`sk_forearm_l`)
- The remaining 14 FMDL bones have parent `-1` and are standalone entries in this embedded FMDL subset; the matching SKL records also have parent `-1` for those names.

## Interpretation

FMDL parent indices are local to the FMDL's embedded bone table. SKL parent indices refer to the larger external skeleton table. The numerical values are not interchangeable, and a GLB hierarchy must not be built by copying FMDL parent integers into the SKL joint array or vice versa.

The six articulated chain bones show a meaningful relationship by name: FMDL carries a compact arm chain, while SKL places the same chain under shoulder/upper-arm records in the full body skeleton. This supports the interpretation that the FMDL subset and full SKL hierarchy serve different structural roles.

## Remaining questions

- Which hierarchy should be represented by the glTF skin joints for this modular mesh, and whether the omitted shoulder parent must be represented as a joint or as an external attachment transform.
- How FMDL mesh-space positions relate to the full-body SKL model-space transforms.
- How to derive node-local transforms and inverse-bind matrices that preserve source rest-pose vertices.
- Whether runtime attachment transforms are applied outside the FMDL bone table.

## Decision

Do not directly reuse either raw parent-index array as the final glTF hierarchy. Preserve name-based remapping and require an explicit attachment/hierarchy conversion proof before GLB export.

## Project impact

No GLB was generated. No player model was assigned to Master League. No runtime asset, APK, or `.Xsave` was modified.
