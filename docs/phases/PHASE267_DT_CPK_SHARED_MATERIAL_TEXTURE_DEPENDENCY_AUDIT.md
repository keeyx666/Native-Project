# PHASE267 — DT CPK Shared Material and Texture Dependency Audit

## Scope and source

Read-only audit of `dt32_x36.cpk` from DT CPK extraction workflow Run #5. The source CPK SHA-256 is `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`. The TOC inventory contains 4,455 entries. Body Global is excluded. No source assets or runtime code were changed.

## Extraction evidence

The WESYS-wrapped MTL payloads were decoded using the `pes_effective_content_base_0x800` offset basis and zlib data beginning after the 16-byte WESYS wrapper.

- `common/character1/model/character/d/modD.mtl`: TOC FileOffset 3,653,632; absolute offset 3,655,680; stored size 239; decoded XML SHA-256 `ddde28e661730a54663e11ad4e96720b414578ed73393bf83db34074a0b409bf`.
- `common/character1/model/character/face/common/hair_d.mtl`: TOC FileOffset 4,046,848; absolute offset 4,048,896; stored size 221; decoded XML SHA-256 `b7970c5e04838a1b2de2089be4f8d40193dbeab2d05ec67f2d7c8798a33e50d0`.

Both are marked `extracted_xml_text` in the Run #5 artifact manifest.

## Direct material and dependency findings

### Character D shared material

The extracted `modD.mtl` defines two materials, both with shader `Game_D`:

- `modD_phone` has a `NormalMap` sampler pointing to `./low_normal.dds`.
- `modDc_phone` also points its `NormalMap` sampler to `./low_normal.dds`; it additionally declares z-test, z-write, two-sided, alpha-test, alpha-reference, alpha-blend, and blend-mode states.

The CPK TOC independently contains the referenced sibling path `common/character1/model/character/d/low_normal.dds` (FileOffset 3,508,224; stored/extract size 134,313). This establishes a direct path-level dependency from both MTL sampler declarations to an existing TOC entry. The DDS payload itself was not decoded or visually inspected in this phase.

### Shared face hair material

The extracted `hair_d.mtl` defines `modD_phone` with shader `Basic_C`, alpha-test enabled, alpha-reference 254, alpha-blend disabled, blend-mode 0, and vector parameters `SpecularColor=(0.035,0.035,0.035,1)` and `Shininess=(0.04,0.5,0.5,0)`. It contains no sampler declarations and therefore provides no direct texture filename binding in this file.

The same TOC lists `common/character1/model/character/face/common/hair_parts_roughness.dds` with stored/extract size 77 bytes. Its name and location alone do not prove that it is consumed by `hair_d.mtl`; the file is not referenced by that MTL. Its DDS validity and role remain unverified.

## Cross-check with mesh pointer audit

PHASE266 found that all 100 sampled `hair_d_x360.model` mesh material pointers resolve to the string `modD_phone`. This phase confirms that the shared face MTL also defines a `modD_phone` material, but the shared definition uses shader `Basic_C`, while the separate character-D `modD.mtl` definition uses shader `Game_D`. These are separate path-scoped material definitions with different shader identifiers. Do not treat them as interchangeable or infer that the character-D normal map is a hair-model texture dependency.

The 99 nested package `hair.mtl` definitions previously examined in PHASE266 remain a separate material source; no alias from `modD_phone` to those definitions is established here.

## Conclusions and unresolved items

1. The two shared MTL files are successfully extracted and XML-validated.
2. Both `modD.mtl` samplers have a direct TOC-resolved dependency on sibling `low_normal.dds`.
3. `hair_d.mtl` defines `modD_phone` with `Basic_C` and no explicit texture sampler.
4. The 77-byte `hair_parts_roughness.dds` TOC entry is not enough evidence to claim a valid texture or a binding.
5. The exact runtime/shader semantics of `Game_D` and `Basic_C`, and the relationship between `hair_d.mtl` and any per-player hair texture resources, remain unresolved.
6.. No material renaming, shader remapping, texture substitution, or GLB export is approved by this phase.

## Integrity

- Read-only audit; original CPK and assets remain unchanged.
- Body Global was not used as a reference.
- Evidence is limited to the named shared MTL files and TOC inventory in Run #5; it does not establish all texture dependencies for every DT CPK package.
