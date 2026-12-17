# KeeyX Phase 148 — SKL Container Audit

## Result

A conservative, read-only header audit was run against the supplied `New Body Global Model v11` character asset tree.

- `.skl` files discovered: **7**
- Files with a complete 16-byte header: **7 / 7**
- Files passing conservative header bounds checks: **7 / 7**
- Invalid/truncated files: **0**
- Files requiring review from these checks: **0**

## What this phase establishes

The first four little-endian 32-bit values in each file were recorded and checked for basic plausibility against the file length. This establishes that all seven files have a consistent, readable header-sized prefix and that the observed fields pass the limited bounds checks implemented here.

## What this phase does NOT establish

This is **not** a decoded skeleton. The available evidence is insufficient to safely assign definitive meanings to all four header fields or to decode bone records, bone names, parent links, bind transforms, inverse-bind matrices, or coordinate conventions. It also does not prove that an external `.skl` is interchangeable with an FMDL's embedded skeleton. No transform conversion, mesh-to-skeleton binding, GLB export, renderer integration, or APK build was performed.

The public FMDL Viewer project documents support for viewing FMDL exports, rendering materials/textures, animation, and helper bones, but that feature description alone is not a binary specification for these seven `.skl` files. See its README: https://github.com/MFGood/FMDL-Viewer (features and format modules).

## Added files

- `tools/pes_model/skl_container_audit.py` — conservative read-only header audit.
- `PHASE148_SKL_CONTAINER_AUDIT.json` — per-file header observations and checks.

## Next technical gate

Before attempting a GLB conversion, decode one representative `.skl` with a verified PES/Fox Engine parser and independently validate its bone count, hierarchy, bind transforms, and coordinate conventions against the corresponding FMDL data. Only after that should a single representative mesh be converted and checked in a GLB viewer.
