# PHASE207 — ANDROID FILAMENT MATERIAL RENDERER SPECIFICATION (BODY V11)

Date: 2026-12-19
Branch: main
Status: specification only; no renderer implementation in this phase.

## Objective

Define a conservative Android material data contract for Body v11 that preserves verified FMDL material roles and mesh UV channels without inventing unavailable PES shader behavior.

## Renderer contract

### 1. Separate geometry attributes from material bindings

Each mesh record must carry:
- vertex attribute layout and source precision;
- UV channel presence (UV0/UV1 independently);
- material-instance reference;
- source material family/shader and technique identifiers;
- source FMDL identity for traceability.

Each material instance must carry:
- shader and technique identifiers;
- named texture roles exactly as decoded from FMDL;
- texture path/reference exactly as resolved by the asset package;
- scalar/vector parameters when present;
- unresolved-role state where source data is absent.

A material role must never imply a UV channel by itself.

### 2. Filament attribute requirements

Filament material definitions declare required vertex attributes using `requires`, including `uv0` and `uv1`. The renderer must compile/select a material variant that requires only channels actually supplied by its mesh. A mesh with UV0 only must not be bound to a material variant that reads UV1.

Filament's material vertex inputs expose UV0 and UV1 separately. Its default UV Y flip must be explicitly controlled per imported asset policy; do not accept the engine default without a source-to-renderer orientation test.

### 3. Texture-role registry

Use a typed role registry, not positional texture arrays:
- `Base_Tex_SRGB`
- `NormalMap_Tex_NRM`
- `SpecularMap_Tex_LIN`
- `Translucent_Tex_LIN`
- other source roles preserved verbatim.

Color-space intent may be recorded from explicit source role suffixes, but channel packing and semantic interpretation must remain unassigned unless supported by the matching shader or validated runtime evidence.

### 4. Unresolved binding behavior

For a missing or unresolved role:
- represent it as unresolved in the material asset record;
- do not substitute a similarly named texture;
- do not silently bind a global fallback that changes appearance;
- allow a diagnostic material variant for development previews only, visibly flagged as a placeholder.

Skin_Occ Base remains unresolved. The existence of `thigh_1_bsm` ... `thigh_6_bsm` does not authorize a selection. Arm/hand Base is likewise unresolved.

### 5. Material family profiles

Profiles below are data contracts, not final shader implementations.

| Family | Required mesh UV attributes | Source roles to retain | Implementation status |
|---|---|---|---|
| Skin_Occ | UV0 | Normal, Specular, Translucent; Base unresolved | Blocked on Base binding and shader semantics |
| Skin_Montage_LNM | UV0 + UV1 | Base, Normal, Specular, Translucent | Blocked on sampler-to-UV and channel semantics |
| Skin | UV0 + UV1 | Base, Normal, Specular | Blocked on sampler-to-UV and shader validation |
| Uniform | UV0 + UV1 | Base, Normal, Specular, stain/mask/markings/pattern roles | Blocked on shader parameter semantics |
| Pants_NB_NC | UV0 + UV1 | Base, Normal, Specular, stain/mask/pattern roles | Blocked on shader parameter semantics |
| Blin_NrmUV | UV0 + UV1 | Base, Normal, Specular | Blocked on sampler-to-UV mapping |
| Blin | Per mesh: UV0, or UV0 + UV1 | Base, Normal, Specular | Can define data schema; visual shader still requires validation |
| Eye | UV0 + UV1 | Preserve all eye-specific roles | Blocked on eye shader semantics and alpha/blend validation |

### 6. Texture decoding and upload

- Keep source FTEX decoding separate from material interpretation.
- Preserve supported source compression metadata and mip-level boundaries.
- Upload only validated decoded image payloads to Filament.
- Never treat a successful container parse as proof that the decoded channel semantics are correct.
- Keep texture caching keyed by canonical asset identity plus color-space/format interpretation; avoid decoding the same texture on every screen open.

### 7. Skinning and vertex data

- Keep skinning attributes and UV attributes independent.
- Preserve source joint indices and normalized weights according to the already documented FMDL-to-renderer conversion contract.
- Do not conflate the UV/material phase with skeleton pairing or animation validation.
- Meshes with unsupported or ambiguous skeleton pairing remain blocked from production player assembly.

### 8. Validation gates before implementation

Required tests:
1. Attribute-layout test: UV0-only mesh cannot bind UV1-reading material.
2. UV fidelity test: imported UV0/UV1 values match source within declared float precision.
3. UV orientation test: explicit flip policy matches reference image; no implicit global flip.
4. Texture role test: each FMDL role resolves to exact asset identity or remains unresolved.
5. Color-space test: sRGB and linear roles are uploaded with correct interpretation only when explicitly established.
6. Missing-role test: unresolved Base does not silently use accessory, dummy, or arbitrary thigh texture.
7. Material-instance test: two meshes sharing a family but different material parameters remain independently configurable.
8. Resource test: textures/materials are cached and released with asset lifecycle; no repeated full asset decode on each screen open.
9. Visual regression test: render reference meshes under fixed lighting and compare against a trusted source render.
10. Device performance test: measure memory, decode time, frame time, and thermal behavior on the target Android device before enabling the full model in ML.

## Evidence and limits

- Filament Materials Guide: materials define named parameters, required attributes, vertex/fragment shader code, and raster state. UV0 and UV1 are separate material vertex inputs; the guide documents default UV Y flipping and the `flipUV` control.
- Body v11 package evidence from Phases 202–206: 78 material instances, 79 mesh records in the UV sample, UV0/UV1 presence, and unresolved Skin_Occ Base.
- The generic Filament guide does not establish PES shader equations, sampler-to-UV assignments, texture channel packing, or MaterialModifier2 runtime behavior.

## Explicit non-goals

This phase does not:
- implement Filament materials or Java renderer classes;
- compile .filamat packages;
- generate GLB or player models;
- alter FMDL/FTEX/SKL source assets;
- alter Android screens, APK, or .Xsave files;
- claim visual parity or successful device performance.

## Next gate

Implement only the neutral asset/material data model and parser tests first. Keep shader/material rendering blocked until matching PES shader semantics and runtime texture overrides are verified. After that, implement one controlled test mesh per family before integrating any player model into Master League.
