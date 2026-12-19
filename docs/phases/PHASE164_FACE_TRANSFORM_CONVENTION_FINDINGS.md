# KeeyX Phase 164 — Face Transform Convention Findings

## Direct binary re-check

The supplied `face.skl` and `MessiPSG2021ALV.glb` were reopened and parsed directly.

For the first three joints, the SKL's twelve floats can be laid out as three rows of four values. Their translation slots (indices 3, 7, 11) agree closely with the world translations reconstructed from the GLB inverse-bind matrices:

| Joint | Translation delta (max axis) |
|---|---:|
| `sk_chest` | < 0.000001 |
| `sk_neck` | < 0.000001 |
| `sk_head` | < 0.000003 |

## Important correction to the transform hypothesis

Although translation matches, the SKL 3x3 orientation block does **not** match the rotation reconstructed from the reference GLB inverse-bind matrices under the direct row-major interpretation.

For example, the SKL `sk_chest` orientation block is:

```
 0       0       -1
 0.9963  0.0857   0
 0.0857 -0.9963   0
```

The reference GLB inverse-bind-derived world matrix has an identity orientation for `sk_chest`. Therefore, the matching translation values do not establish a common full matrix convention.

## Current evidence

- Exact unique joint-name set: 49/49.
- Primary chest/neck/head bind translations: close numerical match.
- Direct orientation-block equivalence: not established.
- Parent hierarchy equivalence: only 3/49 parent relationships match by name.
- Coordinate basis / matrix packing / local-vs-global semantics: unresolved.

## Decision

Do not treat the SKL twelve-float block as a ready-to-use glTF node matrix. Do not generate inverse-bind matrices by simply copying or transposing these values. A basis conversion or a different semantic interpretation may be involved.

## Next validation gate

Use a trusted PES skeleton parser or a second independent PES-to-glTF export of the same source skeleton. Compare a full set of joint transforms and hierarchy, not only the three matching translations. Until that independent check exists, the correct status is **transform semantics unresolved** and the face skin export remains blocked.
