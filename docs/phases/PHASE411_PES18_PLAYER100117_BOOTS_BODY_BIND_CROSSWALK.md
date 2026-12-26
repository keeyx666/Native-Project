# PHASE411 — PES18 Player Appearance 100117 BOOTS-to-BODY bind crosswalk

## Status

The DT33 runtime mapping for Player Appearance 100117 is verified as model code 2011 (`k2011`). A source-backed matrix crosswalk was added to determine whether the boot palette can safely reuse the generic playersuit BODY mesh coordinate space.

The audit is evidence-only. It does not modify or export a skinned BOOTS mesh.

## Source inventory

- BOOTS decoded MODEL: 86,688 bytes; SHA-256 `5684f99271ec86e25464790e1de8f016ea7b04e23b729a666bf027761e059278`.
- BODY decoded playersuit MODEL: SHA-256 `91c663058de8a7b1dd9816fdd3ae3944c6265684aa857bcd3098e8ff8110d39c`.
- BODY SKL decoded payload: SHA-256 `e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a`; 76 records; parent chains acyclic.
- BOOTS palette has eight joints. All eight are present in the full BODY SKL, but only seven occur in the generic playersuit MODEL palette. `dsk_foot_r` is the missing BODY MODEL palette entry.

## Parent and ancestor evidence

The source SKL maps the boot joints as follows:
- `sk_leg_l` -> parent `sk_thigh_l`; `sk_foot_l` -> parent `sk_leg_l`.
- `sk_leg_r` -> parent `sk_thigh_r`; `sk_foot_r` -> parent `sk_leg_r`.
- `dsk_foot_l`, `dsk_foot_r`, `dsk_toe_l`, and `dsk_toe_r` are source SKL roots.

The BOOTS local palette does not carry the complete ancestor chain. The absent named ancestors needed by the leg chains include `sk_thigh_l`, `sk_thigh_r`, and `dsk_hip`. The audit reports them; it does not synthesize missing nodes.

## Matrix crosswalk result

The crosswalk compares two independent candidate relationships:
1. The seven joints shared between BOOTS and the generic playersuit BODY MODEL.
2. All eight BOOTS joints against the mathematical inverse of their full BODY SKL matrices.

For both multiplication orders, no single cross-bone mesh transform is consistent within the configured absolute matrix tolerance of `0.00005`.

| Matrix comparison | Joints | Max deviation across joints | Shared transform |
|---|---:|---:|---|
| BOOTS × inverse(BODY MODEL) | 7 | 0.2168477675 | No |
| inverse(BODY MODEL) × BOOTS | 7 | 0.2428899983 | No |
| BOOTS × inverse(BODY SKL) | 8 | 0.2168477617 | No |
| inverse(BODY SKL) × BOOTS | 8 | 0.2428902190 | No |

The result is not a marginal tolerance miss. The deviations are orders of magnitude larger than the configured threshold. A single GLB mesh-node transform is therefore not supported by the available evidence.

## Decision

- Keep `boots100117-static-preview.glb` static (two geometry meshes, no skin).
- Preserve original BOOTS source weights and bone IDs in the source MODEL and audit records.
- Do not assign invented body ancestors or fabricate inverse-bind transforms.
- Do not create or approve a skinned BOOTS candidate until the actual renderer transform convention and per-joint bind-space mapping are established from independent source evidence.

All gates remain false: source matrix semantics, mesh transform candidate, CPU skinned rest-pose proof, renderer parenting, GANI deformation, and production player assignment.

## Regression and scope

- Added `tools/pes_model/pes18_boots_body_bind_crosswalk.py`.
- Added `tools/pes_model/tests/test_pes18_boots_body_bind_crosswalk.py`.
- Wired the audit into `.github/workflows/test-native.yml` and uploaded its JSON report as a workflow artifact.
- Native workflow run #3715 passed: [GitHub Actions](https://github.com/keeyx666/Native-Project/actions/runs/51877867149).
- Android setup, Gradle/JVM tests, and APK build/upload were skipped on `KeeyX-Final`.

No UI, layout, drawable, navigation, roster, save data, `main`, or other branch was changed.
