# PHASE269 — DT CPK Face Occlusion MTL/Sampler/Texture Provenance Audit

## Scope

Read-only interpretation of the DT32 CPK audit artifact from workflow run #15 (run ID 50557240172), plus a fail-closed improvement to the audit report generator. Body Global is excluded. Original CPK, MODEL, MTL, XML, and DDS payloads are not modified. No GLB is exported.

## Source and workflow evidence

- Source CPK: `dt32_x36.cpk`.
- Workflow run #15 completed with conclusion `success`.
- Artifact: `dt-cpk-shared-hair-materials`, artifact ID `17337323647`.
- Artifact digest: `sha256:5c468c6863dc8dc5dffad587dcd5c334a7106c2aa285db622f9493be94251ba4`.
- Run head at time of audit: `42115a92abe7542819be7e5fa5982bd36a6925f9`.

## Directly observed MTL records

Two distinct MTL TOC paths define a material named `eyeocclusion_lambert` with shader `Overlay`:

1. `common/character1/model/character/face/common/face.mtl`
   - Sampler: `DiffuseMap`
   - Reference: `./EyeOcclusion01.dds`
   - sRGB: `1`
   - min/mag filter: `linear`
   - U/V address: `clamp` / `clamp`

2. `common/character1/model/character/face/montage/facial.mtl`
   - Sampler: `DiffuseMap`
   - Reference: `model/character/face/common/EyeOcclusion00.dds`
   - sRGB: `1`
   - min/mag filter: `linear`
   - U/V address: `wrap` / `clamp`

The material node also declares depth test on, depth write off, alpha test on, alpha blend on, blend mode 0, and DepthBias x=0.005 in the inspected shared material record. These are source XML values, not a claim about renderer implementation.

## DDS payload evidence

The DT32 CPK TOC contains both paths:

- `common/character1/model/character/face/common/EyeOcclusion00.DDS`
- `common/character1/model/character/face/common/EyeOcclusion01.DDS`

Both entries decode from WESYS and pass structural DDS header validation. The captured audit log reports 128×64, DXT5, and the same stored SHA-256 (`638fdd6a0795b18162dccc6d3a28f1a098141bebc707ed1c61388f5d184783de`) and decoded SHA-256 (`77b031b486ab7f13ff91325bd0462dabacc8783a0e955c6b88f18d574099fac2`) for both paths. This establishes byte-identical payloads in this CPK revision, not identical semantic roles in every model family.

## Resolver defect and correction

The previous dependency scanner performed case-sensitive TOC path matching. It therefore marked references unresolved when the MTL used `.dds` but the TOC path used `.DDS`. The new scanner:

- normalizes relative and root-relative paths without rewriting source strings;
- tries exact path resolution first;
- allows a unique case-insensitive TOC path match as a separately labeled result;
- reports ambiguous case-insensitive matches as ambiguous, never choosing one;
- keeps sampler and state records attached to their enclosing material node.

Regression tests cover case-insensitive resolution, root-relative resolution, sampler ownership, and ambiguous matches. The DT CPK extraction workflow now runs these tests before inventory/extraction.

## Relationship to MODEL mesh pointer evidence

PHASE266 directly resolves the sampled per-player face MODEL mesh material pointers to section-6 names:

- mesh 0 → `face_phong`
- mesh 1 → `eyelash_mat`
- mesh 2 → `eyeocclusion_lambert`
- mesh 3 → `head_phong`

This phase confirms that the two shared MTL paths each contain an `eyeocclusion_lambert` definition, but it does **not** prove which MTL path is selected by each individual nested face package or montage model. The two paths are separate source scopes and must remain separate until a model/package reference, XML binding, or package manifest explicitly selects one.

The per-player companion `face.mtl` files in the PHASE266 sample also remain a distinct source population from the top-level shared CPK `face/common/face.mtl`. Similar basename or material-name equality alone does not prove file identity or precedence.

## Open questions / next audit

1. Trace each sampled face MODEL package to its actual companion MTL path using package-local file inventory and XML/model references; classify montage and non-montage families separately.
2. Compare material definitions and sampler attributes across multiple package IDs; do not collapse the two shared MTL records into one universal mapping.
3. Confirm the runtime path-root rule for `model/character/face/common/...` from package metadata or a second independently validated asset family.
4. Inspect the two DDS images/channels only after preserving the extracted byte hashes and provenance; structural validity does not establish visual meaning.
5. Keep eyelash and other material samplers in the same per-material provenance audit.

## Gate status

- PHASE266 face mesh pointer → section-6 material name: CONFIRMED for the 90 sampled face models.
- Shared MTL definitions for `eyeocclusion_lambert`: CONFIRMED for the two listed TOC paths.
- Sampler declarations and path references: CONFIRMED from decoded XML.
- DDS structural validity: CONFIRMED for both named paths.
- Unique resolver path after case-fold: expected to be regression-tested by the updated workflow; do not mark CI regression tests passed until the new run finishes.
- Per-model selection between `face.mtl` and `facial.mtl`: UNRESOLVED.
- Universal material mapping across all DT CPK packages: NOT ESTABLISHED.
- Shader runtime semantics, UV usage, and final visual appearance: NOT ESTABLISHED.
- GLB export: BLOCKED pending mesh, UV, skinning, hierarchy, transform, material, and texture validation.

## Integrity

No original asset was edited. No Body Global data was used. No runtime material assignment was changed. The only code change improves audit reporting and adds regression coverage; source assets remain read-only.
