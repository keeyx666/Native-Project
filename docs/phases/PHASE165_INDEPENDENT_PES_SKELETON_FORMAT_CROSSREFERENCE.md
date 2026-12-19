# KeeyX Phase 165 — Independent PES Skeleton Format Cross-Reference

## Independent format evidence

The open-source `the4chancup/pes-model-blender` format notes document that PES18+ `.skl` files store the same per-bone transformation-matrix information described for PES16/17 model Section 0. The notes describe a 48-byte `float32matrix34` record: a 3×4 matrix of 32-bit floats, one matrix per bone ID. Bone IDs follow the order of the matrix records; the corresponding names use the same ID scheme in the name table. The companion `PesSkeletonData.py` documents the intended PES skeleton/render-parent relationships and notes that some face bones are point bones.

Sources:
- https://github.com/the4chancup/pes-model-blender/blob/master/format.txt (Section 0: Bone information)
- https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/PesSkeletonData.py

## What this confirms for KeeyX v11

The observed 56-byte record layout in the supplied SKL files is consistent with:
- a 4-byte absolute name-string offset,
- a 4-byte signed parent/reference field in the record,
- a 48-byte matrix34 payload.

This is now supported by an independent PES format reference rather than only by the raw binary layout.

## Important correction to earlier comparison wording

Phase 164 compared the SKL matrix's 3×3 block directly against the orientation reconstructed from GLB inverse-bind matrices. That is not a valid equivalence test by itself: the PES documentation describes SKL values as bone transformation matrices, while the GLB accessor contains inverse-bind matrices. A direct element-by-element comparison can therefore differ because one representation may be a bind transform and the other its inverse, with additional coordinate/basis and hierarchy conventions to account for.

The previously observed close chest/neck/head translation values remain observations, but they do not prove direct matrix equivalence. The Phase 164 orientation mismatch must be treated as **inconclusive**, not as proof that the SKL rotation data is wrong.

## Current gate

- SKL matrix34 payload format: **supported by independent PES format documentation**.
- Per-bone matrix ID/name ordering: **documented for the PES model Section 0 equivalent**.
- Exact semantic meaning and multiplication convention of the supplied SKL records: **requires validation against the specific PES18+ SKL reader/importer implementation**.
- Correct parent/reference field interpretation for these SKL records: **not yet fully proven by the current KeeyX parser**.
- Conversion to glTF node local transforms and inverse-bind matrices: **not yet approved**.
- FMDL-to-GLB skinned export and runtime player integration: **still blocked**.

## Next controlled validation

Implement an independent reference comparison that:
1. Parses the full 3×4 SKL matrix payload without rearranging values.
2. Maps each matrix record to its exact name.
3. Establishes whether the stored matrix is local, global, or bind-space through a trusted PES18+ importer.
4. Verifies matrix multiplication order and coordinate basis.
5. Derives glTF inverse-bind matrices from the verified skeleton, rather than copying the reference GLB's matrices.
6. Validates one facial mesh and one representative arm mesh before scaling.

No runtime asset, player record, save data, or APK was changed in this phase.
