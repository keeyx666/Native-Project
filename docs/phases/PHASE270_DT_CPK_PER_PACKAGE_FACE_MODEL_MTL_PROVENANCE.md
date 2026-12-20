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

## Evidence boundary / pending CI

Workflow run for this change: https://github.com/keeyx666/Native-Project/actions/runs/50557769213

The workflow must complete before any sample counts, model-to-MTL matches, or package coverage are reported as verified. The audit script has not yet been independently validated against the new artifact at the time this document is authored.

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
