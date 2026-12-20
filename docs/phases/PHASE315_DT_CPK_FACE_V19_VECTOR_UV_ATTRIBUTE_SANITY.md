# PHASE315 — DT CPK FACE v19 Vector and UV Attribute Sanity

## Scope

Read-only numerical validation of position, normal, tangent, bitangent, and UV0 fields already located by PHASE311. The audit covers only the two strictly complete FACE-high v19 samples (CPK 068/player 3214 and CPK 094/player 881). No Body Global data was used; no source asset was modified; no GLB was emitted.

## Normal / tangent / bitangent validation

Meshes 0 and 3 contain normal, tangent, and bitangent streams. Each stream contains one tripleFloat32 vector per vertex.

Both samples pass:
- all vector components finite;
- each normal, tangent, and bitangent length within 1e-4 of 1.0;
- pairwise dot products between the three basis vectors no greater than 2e-4 in absolute value.

Observed maximum deviations:

| Mesh | Player | Normal max unit error | Tangent max unit error | Bitangent max unit error | Max pairwise dot |
|---:|---:|---:|---:|---:|---:|
| 0 | 3214 | 1.31e-7 | 1.23e-7 | 1.24e-7 | 1.385e-4 |
| 0 | 881 | 1.30e-7 | 1.25e-7 | 1.26e-7 | 7.016e-5 |
| 3 | 3214 | 1.20e-7 | 1.10e-7 | 1.15e-7 | 7.556e-5 |
| 3 | 881 | 1.07e-7 | 1.11e-7 | 1.09e-7 | 7.556e-5 |

This supports the normal/tangent/bitangent attribute interpretation for these two complete samples. It does not establish the final coordinate handedness or renderer-specific tangent convention.

Meshes 1 and 2 do not declare normal/tangent/bitangent fields; the audit does not synthesize them.

## Position and UV0 validation

All position and UV0 components are finite. UV values are preserved as stored; the audit does not clamp, flip, or normalize them.

| Mesh | Player | U range | V range |
|---:|---:|---:|---:|
| 0 | both | 0.15204–0.84796 | 0.15330–0.85477 |
| 1 | both | 0.00000–1.00000 | 0.015625–0.984375 |
| 2 | both | -0.994225–-0.006433 | 0.009657–0.992535 |
| 3 | both | 0.00010–0.999901 | 0.353604–0.998217 |

Mesh 2's U values are entirely negative. This is a real stored convention in both samples and must not be silently clamped to [0,1]. The relevant sampler uses wrap for U and clamp for V, which is consistent with preserving the source values for the current material path.

## Implementation and local validation

Added:

- tools/pes_model/dt_cpk_face_v19_attribute_semantics_audit.py
- tools/pes_model/tests/test_dt_cpk_face_v19_attribute_semantics_audit.py

The audit reuses the strict geometry decoder, validates vector lengths and orthogonality, checks finite positions/UVs, and records UV bounds without altering the data. Three new regression tests pass for unit vectors, negative-U preservation, and non-finite rejection.

Local run:
- 2 strictly complete samples audited.
- 0 attribute sanity failures.
- Both samples pass all available normal/tangent/bitangent and finite-value checks.

## Gate decision

- Position field bounds and finite values: PASS.
- Normal/tangent/bitangent fields: PASS numerical sanity on meshes 0 and 3.
- UV0 fields: PASS finite-value checks; negative U on mesh 2 must be preserved.
- Coordinate handedness and final engine UV convention: OPEN.
- Texture payload completeness and rendered material parity: OPEN.
- Skin matrix spaces, hierarchy, and animated deformation: OPEN.
- GLB export: STILL BLOCKED.
- Original assets: UNCHANGED.
- PR #3: untouched and unmerged.
