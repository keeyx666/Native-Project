# PHASE335 — Body v11 arm.fmdl Skinned GLB Conversion Gate

Date: 2026-12-20
Base: `main`
Source archive: `New.Body.Global.Model.v11.zip`

## Source integrity

The directly attached archive was read from the conversation upload and verified:

- Size: **62,480,376 bytes**
- SHA-256: `177d7350c27326b4b0f42c0d35ed165babb029cc16d6824985c3ed63fb6ca84a`
- ZIP entries: **163 files**
- Uncompressed file payload: **75,386,804 bytes**
- Common-package inventory: **63 FMDL files**, plus the seven supplied SKL files.

The archive hash matches the previously verified Body v11 Release asset. The original archive and its contents were not modified.

## First sample selected

The controlled first sample remains:

- `common/arm.fmdl`
- `common/body.skl`

The exact archive was re-opened and the sample was independently inspected.

### FMDL mesh and skin evidence

- FMDL size: **89,957 bytes**
- Embedded bone entries: **20**
- Embedded bone names are unique.
- Meshes: **1**
- Vertices: **1,690**
- The mesh has both skin-weight and skin-index channels.
- All **1,690** vertices have nonzero total skin weight.
- Nonzero local influence slots: **0–6, 8–19** (18 used slots).
- Every active local slot resolves through the mesh bone group to an embedded FMDL bone name.
- No active local index exceeds the bone-group length.

### External SKL name correspondence

- `body.skl` header: magic 12, **175** records, **56-byte** record size.
- All 20 embedded FMDL bone names resolve to exactly one unique `body.skl` record.
- All 20 sampled 3×3 rotation blocks are finite and numerically close to orthonormal:
  - maximum absolute `R·Rᵀ − I` error: **1.2653×10⁻⁷**
  - determinant range: **0.99999988–1.00000012**

This confirms structural name correspondence and well-formed sampled rotations. It does not, by itself, establish the correct render hierarchy or transform convention.

## Hierarchy and bind-space gate

The FMDL embedded parent indices are local to its 20-entry subset. The SKL parent indices address the full 175-entry skeleton. For example, the articulated FMDL chain uses compact local parents, while the corresponding SKL chain places upper arms below shoulder records.

Therefore, neither parent-index array can be copied directly as the final glTF joint hierarchy. The omitted shoulder attachment and the mapping from FMDL mesh space to full-body SKL space remain unresolved.

The existing Phase 181 evidence also leaves SKL rotation conversion unresolved. The matching-name reference GLB is not proven to originate from this exact Body v11 pair. Do not transpose matrices, apply an axis remap, copy inverse-bind matrices, or invent attachment transforms.

## Decision

**Skinned GLB export remains blocked at the transform/hierarchy gate.**

A GLB with guessed joint transforms or inverse-bind matrices would be structurally plausible but could deform incorrectly. It would not satisfy the requested first validated skinned GLB.

## Next required evidence

1. Establish the authoritative runtime attachment/render hierarchy for this modular arm mesh.
2. Establish the exact mesh-space and SKL bind-space transform convention from a trusted export or runtime trace.
3. Derive node-local transforms and inverse-bind matrices from that verified convention.
4. Export the sample while preserving source positions, normals, UVs, triangle indices, and all four skin influences.
5. Run GLB structural validation, CPU rest-pose parity, and at least one known articulated deformation test.
6. Only after those pass, consider integration into the KeeyX player pipeline.

## Project impact

- No GLB was generated or labelled as complete.
- No original FMDL, SKL, FTEX, CPK, or FPK source bytes were changed.
- No Master League player assignment, Android runtime asset, APK, or `.Xsave` was modified.
