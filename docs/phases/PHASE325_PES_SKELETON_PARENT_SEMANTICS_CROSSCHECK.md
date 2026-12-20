# PHASE325 — PES Skeleton Parent-Semantics Cross-Reference

## Objective
Clarify the distinction between the SKL parent/reference field and the render hierarchy before deriving GLB node parents. This phase is a read-only cross-reference; it does not change any source skeleton or generate a player model.

## Independent source inspected
- `the4chancup/pes-fmdl-blender/pes-fmdl/PesSkeletonData.py`
- Public source: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/PesSkeletonData.py
- The source defines a `Bone` record with separate `sklParent` and `renderParent` properties. It also contains a PES2018 skeleton bone table.

This is stronger evidence that PES tooling distinguishes the SKL parent relationship from the hierarchy used to render/visualize the character. It is a format-family reference, not proof that every Body v11 asset revision uses an identical runtime hierarchy.

## Direct examples in the reference table

| Bone | SKL parent | Render parent |
|---|---|---|
| `sk_chest` | `sk_belly` | `sk_belly` |
| `sk_neck` | `sk_chest` | `sk_chest` |
| `sk_head` | `sk_neck` | `sk_neck` |
| `dsk_scm` | none | `sk_neck` |
| `dsk_neckback` | none | `sk_neck` |
| `dsk_hair` | none | `sk_head` |
| `skf_jaw` | none | `sk_head` |

The table explicitly assigns render parents to several bones whose SKL parent is `None`. Thus, a converter must not assume that a missing SKL parent means a bone is a render root, nor copy a render-parent table into the SKL parent column.

## Reconciliation with existing KeeyX evidence

- PHASE165: SKL records are 56 bytes, with a 48-byte matrix34 payload and a parent/reference field. Exact field semantics and GLB conversion remained open.
- PHASE180: the 17 ambiguous FMDL/SKL pairings remain unresolved; package membership and bone-name overlap do not determine the intended skeleton.
- PHASE181: direct transform transfer to GLB remains blocked; a matching joint-name set does not prove parent, matrix, or bind-space equivalence.
- PHASE316: FACE DT CPK hierarchy and matrix semantics remain independently unresolved. This Body v11 reference is not used to fill FACE hierarchy gaps.

## Engineering decision

1. Keep the parsed SKL parent/reference field as its own data column.
2. Keep render-parent relationships as a separate, explicitly sourced mapping.
3. Do not synthesize render nodes from missing SKL parents.
4. Do not assume the PES2018 reference table is an exact replacement for the Body v11 runtime hierarchy.
5. Do not generate inverse-bind matrices until the exact asset's matrix convention, coordinate basis, and hierarchy have been validated together.
6. Keep the 17 ambiguous FMDL/SKL pairings blocked from automatic selection.

## Next required evidence
For the controlled `arm.fmdl + body.skl` sample, compare the exact 20 used bone names and SKL record indices against a same-revision authoritative runtime/render hierarchy source. Then derive candidate node-local transforms and test source-rest-pose vertex parity before exporting a skinned GLB.

For the complete player, the same distinction must be resolved for body, face, hands, boots, and any auxiliary bones used by clothing/accessory meshes.

## Scope and integration status
- FACE DT CPK assets were not used as a Body v11 reference.
- No source CPK, FMDL, SKL, or FTEX bytes were modified.
- No new GLB, Android asset, player registry entry, APK, or `.Xsave` was created or changed.
- No CI or device-render success is claimed by this documentation-only phase.

## Decision
**Parent-semantics evidence improved; skinned GLB remains blocked.** The next gate is a same-revision hierarchy and transform proof for one controlled body sample, not a speculative full-player assembly.
