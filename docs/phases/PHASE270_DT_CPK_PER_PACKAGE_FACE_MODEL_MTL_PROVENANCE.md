# PHASE270 — DT CPK Per-Package Face MODEL → MTL Provenance Audit

## Scope

Continue the DT CPK investigation using the nested per-player FACE CPK packages extracted from `MINI.PATCH.PES18.V1.zip` under the existing Face CPK Extraction Probe workflow. Body Global is explicitly excluded. The separate top-level `dt32_x36.cpk` shared-MTL inventory is used only as a separate source population; it is not treated as a substitute for a package-local MTL.

No original archive, nested CPK, MODEL, MTL, XML, or DDS asset is modified. No GLB is exported.

## Why this phase is necessary

PHASE266 records 90 sampled `face_high_x360.model` files with the consistent mesh-pointer/name result:

- mesh 0 → `face_phong`
- mesh 1 → `eyelash_mat`
- mesh 2 → `eyeocclusion_lambert`
- mesh 3 → `head_phong`

It states that these names correspond to definitions in associated per-package `face.mtl` files. The later shared DT32 CPK MTL scan found two separate shared definitions:

- `common/character1/model/character/face/common/face.mtl` references `EyeOcclusion01.dds`.
- `common/character1/model/character/face/montage/facial.mtl` references `EyeOcclusion00.dds`.

Those shared MTL paths are not proof that every nested player package uses either one. Similar names, matching basenames, and package proximity alone must not be used to infer runtime selection.

## Implemented audit

Added `tools/pes_model/dt_cpk_face_model_mtl_provenance.py`. It is a read-only per-package audit that:

1. Finds each extracted `face_high_x360.model` under the nested CPK extraction root.
2. Validates/decompresses the 16-byte WESYS wrapper and requires MODEL version 19.
3. Reads the 11-entry section table, section 4 mesh records, and section 6 material-name pointer array with bounds checks.
4. Resolves the section-4 material pointer against aligned section-6 pointer slots using the PHASE266 byte-offset method.
5. Searches only the same extracted `cpk_NNN` package for MTL candidates.
6. Parses package-local MTL material names, shader names, and sampler attributes.
7. Reports only exact material-name matches. It does not infer by MTL order, filename similarity, or basename fallback.
8. Preserves per-model hashes, package MTL hashes, and unresolved/failed model records.

The Face CPK Extraction Probe workflow now invokes this audit and uploads its JSON report with the existing extraction artifacts.

## Verified rerun results

The corrected audit completed successfully in workflow run:
https://github.com/keeyx666/Native-Project/actions/runs/50557930944

Artifact: `keeyx-face-cpk-probe` (artifact ID `17337562996`).

- 29 `face_high_x360.model` files were inventoried.
- 2 models parsed successfully as WESYS-wrapped MODEL v19.
- 2 WESYS-wrapped models failed strict decompression-size/stream validation (IDs 1080 and 2137).
- 25 models have non-WESYS/unrecognised 16-byte prefixes in this sample. Each observed prefix is distinct. No decryption, brute-force transform, or guessed decompressor was attempted.
- The 2 successfully parsed models (player folders 3214 and 881) each have exactly one same-folder `face.mtl`; no `facial.mtl` was present for those models.
- Each parsed model has 4 mesh records and all 4 names resolve to exactly one same-folder `face.mtl` definition. No hair MTL is included in face-material candidate selection.

### Exact confirmed model-to-MTL mapping

Both player models resolve identically:

| Mesh | Material name | MTL shader | MTL sampler references |
|---:|---|---|---|
| 0 | `face_phong` | `Wrinkle_Face` | `face.dds`, `face_normal.dds`, `face_specular_roughness.dds` |
| 1 | `eyelash_mat` | `Constant` | `model/character/face/common/face_eyelash.dds` |
| 2 | `eyeocclusion_lambert` | `Overlay` | `eye_occlusion.dds` |
| 3 | `head_phong` | `Wrinkle` | `face.dds`, `face_normal.dds`, `face_specular_roughness.dds` |

The same-folder `face.mtl` SHA-256 is identical for both tested players:
`6cb3ef5175e335219b657902b3607ffe975fab0debd434c361adada635dd91c6`.

Model SHA-256:
- Player 3214: `5bbc7aaff076ae515dc085ae2e0cac837860a569709171c2f73b03647758e677`
- Player 881: `b5c2ea8ce6a703d79b149a654977a62085ab8051932e6462840237227a03dcb9`

The exact MTL path `./eye_occlusion.dds` is a player-local reference for both parsed models. This is direct evidence for those two packages and does not establish that shared `EyeOcclusion00.DDS` or `EyeOcclusion01.DDS` is used by them.

The audit workflow's success means the inventory/extraction/audit steps completed and artifacts were uploaded. It does not mean all 29 model payloads were decoded. The 27 model parse failures remain explicitly unresolved.

## Required interpretation after workflow completion

For every model, keep these relationships distinct:

- mesh pointer → section-6 material-name slot;
- section-6 material name → exact package-local MTL material definition;
- package-local MTL sampler → exact texture reference;
- texture reference → exact file within the same package or explicitly identified external DT CPK path;
- texture bytes → decoded DDS structure and hash.

A package-local MTL definition establishes a strong package association, but not by itself the game's runtime precedence rule if multiple MTL files in the same package define the same name. Duplicate definitions must be listed and left unresolved until source metadata or runtime reference proves which one is selected.

## Gates

- Model pointer parsing: per-model pass/fail with exact source hash.
- Exact package-local material definition: confirmed only where one or more exact-name definitions are reported; duplicates remain ambiguous.
- MTL selection/precedence: unresolved unless directly referenced by package metadata or model/package manifest.
- Sampler and DDS chain: must be traced from the exact matched MTL definition, not from a shared MTL with the same basename.
- UV, skinning, hierarchy, transforms, shader runtime semantics, and final appearance: separate validation gates.
- GLB export: blocked until all required geometry, rig, material, and texture gates are validated.

## Integrity

No Body Global data used. No original assets changed. No runtime material mapping changed. No GLB exported. PR #3 is not merged.
