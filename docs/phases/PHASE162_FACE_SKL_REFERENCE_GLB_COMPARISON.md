# KeeyX Phase 162 — Face SKL vs Reference GLB Hierarchy Comparison

## Inputs
- KeeyX v11 `common/face.skl` extracted from the user-supplied `New.Body.Global.Model.v11.zip`.
- User-supplied `MessiPSG2021ALV.glb`.

## Results

| Check | Result |
|---|---:|
| KeeyX SKL records | 49 |
| Reference GLB skin joints | 49 |
| Exact unique bone-name set match | 49 / 49 |
| Parent relationship matches by bone name | 3 / 49 |
| Raw SKL translation candidate within 0.0001 of GLB world translation | 5 / 49 |
| Median translation-candidate difference | 0.374135 |
| Maximum translation-candidate difference | 0.452136 |

The three primary chain names `sk_chest`, `sk_neck`, and `sk_head` have matching parent relationships. Most other facial joints are parented differently in the reference GLB: its joint nodes are largely arranged directly below the chest node, while the KeeyX SKL contains a more detailed parent hierarchy.

## Interpretation

- The 49/49 exact name-set match is confirmed.
- The GLB joint order must be mapped by name, not assumed to match SKL record order.
- Parent hierarchy is materially different for most joints.
- The twelve SKL float values have not yet been proven to use the same transform convention as glTF node matrices. The comparison used values 3, 7, and 11 as a *translation candidate* only; it does not certify that interpretation.
- The reference GLB's inverse-bind matrices cannot be reused for KeeyX merely because names match.

## Gate

**Name-set correspondence: PASS.**  
**Parent hierarchy equivalence: FAIL for direct equivalence (3/49 matches).**  
**Transform convention and bind-pose equivalence: NOT VERIFIED.**  
**Direct transfer of reference GLB skin data: BLOCKED.**

## Next step

Use KeeyX's own SKL hierarchy and transforms to construct a separate skeleton, map each FMDL bone-group local index to the correct global joint index, and derive inverse-bind matrices from the verified bind pose. Test one facial mesh with the KeeyX skeleton before scaling to the complete model.
