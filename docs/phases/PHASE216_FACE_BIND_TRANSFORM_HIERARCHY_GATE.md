# PHASE216 — FACE BIND TRANSFORM AND HIERARCHY RECONCILIATION GATE

Date: 2026-12-19  
Branch: main  
Scope: read-only follow-up of the supplied Body v11 `face.skl`, the Phase 215 facial influence/name map, and the reference `MessiPSG2021ALV.glb`. No source asset is modified.

## Direct face.skl record audit

The source file has:
- magic: 12;
- 49 records, 56 bytes each;
- name table at byte 2,756;
- 45 records with parent index -1 and four records with non-root parents;
- finite 3×4 float payloads for every record;
- no invalid parent indices or parent cycles.

The row-major 3×3 payload blocks are numerically close to orthogonal (maximum observed `R·Rᵀ - I` absolute residual approximately `9.76e-7`; determinant range approximately `0.9999990–1.0000006`). This is only a numerical sanity check. It does not establish whether the payload is a global bind transform, a local transform, or which coordinate convention a renderer must use.

## Hierarchy facts that must remain separate

- `face.skl`: `sk_chest` (record 0) is root; `sk_neck` (1) is parented to 0; `sk_head` (2) is parented to 1.
- Most facial records are roots in the SKL table.
- Phase 215 found the FMDL embedded hierarchy differs for `skf_lip_volume`: FMDL parent index 26 (`skf_lip_t_c`), while the matching SKL record 42 has parent -1.
- Phase 215 also found the FMDL head/neck parent relationship differs from the SKL record hierarchy.

Do not silently convert these parent indices into one shared hierarchy. FMDL embedded bone hierarchy, SKL parent indices, and a renderer's node hierarchy are separate data structures until a verified conversion rule connects them.

## Reference GLB comparison boundary

The reference GLB has 49 skin joints and matching joint-name coverage, but it is a separate asset. Its self-consistent bind-pose result is evidence about that GLB only. Matching names do not establish:
- source asset identity or intended FMDL/SKL pairing;
- equivalent joint ordering;
- equivalent parent hierarchy;
- equivalent bind-space coordinate system;
- reusable inverse-bind matrices.

No reference GLB inverse-bind matrix is authorized for the Body v11 face export.

## Phase 216 decision

**PASS:** face.skl record structure, names, parent references, and numeric payload sanity checks.

**BLOCKED:** deriving glTF local joint transforms and inverse-bind matrices from the Body v11 pair. The evidence does not yet identify a verified PES transform convention and source-to-renderer conversion.

## Next acceptable evidence

One of the following is required before exporting the face skin:
1. a known-good Body v11 face conversion from an authoritative PES converter/runtime, including the resulting joint hierarchy and bind matrices; or
2. an independently verified source bind-pose reference that allows the generated neutral-pose GLB vertices and joint transforms to be compared against the original model.

Then require source-to-GLB rest-pose vertex parity, glTF inverse-bind identity at rest, and one controlled facial deformation before Filament integration.

No GLB was generated. No player model was assigned. No player registry, Android UI, APK, or `.Xsave` data was changed.
