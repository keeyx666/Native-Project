# PHASE267 — DT CPK Shared Hair Material Candidates

## Scope

Read-only follow-up to PHASE265/266 using the Run #82 CPK TOC inventories. Body Global is excluded. The report inventories CPK directory metadata; it does not contain the payload bytes of every listed file.

## New TOC evidence

The `dt32_x36.cpk` directory table contains these shared resources:

- `common/character1/model/character/face/common/hair_d.mtl` — 221 bytes.
- `common/character1/model/character/d/modD.mtl` — 239 bytes.
- `common/character1/model/character/face/common/face.mtl` — 424 bytes.
- `common/character1/model/character/face/common/headHi.mtl` — 201 bytes.

The same CPK also contains many editable-hair model variants under `common/character1/model/character/face/edithair/model/`, with paths such as `lg_af_bk_NM/hair_d_x360.model` and companion hair MTL files in the corresponding editable-hair directories.

The `dt36_x36.cpk` TOC contains:
- `common/character0/model/character/face/real/base/face.xml` — 204 bytes.
- `common/character0/model/character/face/real/base/hair.xml` — 62 bytes.

The nested player MODEL samples in Run #82 resolve their hair mesh to section-6 name `modD_phone`. The per-player `hair.mtl` definitions examined use names such as `hairTubeShader`, `head_phong`, `hairparts_htShader`, and `hairparts_transfer_htShader`; no direct string equality with `modD_phone` was found.

## Candidate status

- `hair_d.mtl` is a strong path-level candidate because it is in the shared face/common resource directory and is explicitly named for hair.
- `modD.mtl` is another candidate because the MODEL material key begins with `modD`, but its path is the general character/d directory, so the name similarity alone is not proof.
- The `hair.xml` companion in dt36 may describe selection or resource references, but its contents are not present in the TOC report.
- No candidate is confirmed as the resolver for `modD_phone` until the actual MTL/XML payloads are decoded and their definitions or references inspected.

## Data availability limitation

Run #82's report JSON records paths, file sizes, offsets, and IDs for these TOC entries. It does not include the actual contents of `hair_d.mtl`, `modD.mtl`, `hair.xml`, or all associated assets. The artifact's extracted decoded assets include the sampled nested face packages and a small set of candidate files, but not these shared MTL/XML payloads. Therefore this phase does not claim a shader mapping.

## Next required evidence

1. Extract the exact TOC payloads for `hair_d.mtl`, `modD.mtl`, and `hair.xml` from their original DT CPKs.
2. Preserve and record source CPK SHA-256, TOC path, file offset, packed size, extract size, and extracted SHA-256.
3. Parse their XML and compare declared material names, shader names, texture references, and any model/material-set keys against `modD_phone`.
4. Confirm the relationship across multiple hair MODEL IDs and at least one editable-hair asset family before defining an alias.

## Safety and integrity

No source CPK, MODEL, MTL, XML, or texture was modified. No runtime code or validator was changed. No Body Global reference was used. Hair shader assignment remains unresolved; no GLB material conversion is approved from this evidence alone.
