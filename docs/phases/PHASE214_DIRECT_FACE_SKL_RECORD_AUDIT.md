# PHASE214 — DIRECT FACE.SKL RECORD AUDIT

Date: 2026-12-19  
Branch: main  
Scope: read-only inspection of the supplied Body Global Model v11 `face.skl` paired as the current facial candidate. This is not a proof of FMDL/SKL pairing or a GLB export.

## Source identity

- File: `Assets/pes16/model/character/common/face.skl`
- Size: 3,409 bytes
- SHA-256: `869d1c481cd311444734e91764c9713f52fe994db5eb616b416dfe8793e2c11b`
- Header: magic 12, 49 records, 56 bytes per record
- Name table begins at byte 2,756 (12 + 49 × 56).

## Direct validation performed

- All 49 record names decoded as non-empty ASCII strings.
- All 49 parent indices are within range or -1; no self-parent references.
- Parent-chain walk found no cycles.
- All 12-float transform payloads are finite.
- Treating the payload's 3×3 portion as row-major, the largest orthogonality residual of R·Rᵀ against identity is approximately 9.76e-7; determinant range is approximately 0.9999990–1.0000006. This is a numeric sanity check only, not proof of the PES-to-glTF transform convention.
- The file contains 45 records with parent -1 and four non-root records. This topology must be preserved as source evidence; it must not be silently flattened or “fixed”.

## Face-related record names observed

The record table includes `sk_chest`, `sk_neck`, `sk_head`, `skf_jaw`, brow, eyelid, eye, nose, cheek, and lip records. The full record names and source ordering remain in the original file; no indices have been remapped.

## Decision

This confirms that the supplied SKL record table is structurally readable and numerically finite. It does **not** establish:
- that `facial.fmdl` is definitively intended to use this SKL rather than another candidate;
- that FMDL influence indices map to SKL record indices in the same order;
- the required parent-local transform conversion;
- inverse-bind matrices or rest-pose vertex parity;
- FTEX pixel decoding, material semantics, or facial deformation behavior.

Therefore no skinned GLB was generated and no player registry entry was enabled. The Phase 184 evidence gate remains in force: do not guess axis conversion, transpose matrices, flatten hierarchy, or borrow inverse binds from the reference GLB.

## Next required evidence

The next implementation gate is an independently validated FMDL-to-SKL joint mapping and source bind-space interpretation, preferably from a known-good Body v11 runtime/converter output. Then validate source vertex positions against a generated neutral-pose GLB before any animation or Filament integration.

No Android UI, APK, or `.Xsave` data was changed in this phase.
