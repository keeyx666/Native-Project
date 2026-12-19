# PHASE256 — Hair-High Hierarchy Evidence Boundary and LOD Cross-Check

## Scope
Read-only inspection of the five compact hair-high models (1080, 2137, 3214, 881, 922) and their corresponding hair-d files from the run-6 extraction artifact. The audit checks whether the currently decoded MODEL root arrays expose an independently verifiable parent-child skeleton hierarchy or an alternate hierarchy source within the extracted player folders.

## Hair-high structural observations
All five hair-high files share the validated root-array layout:
- section 0: 3 records, 4 bytes each (bone/group data under the current parser);
- section 1: 2 geometry records, 20 bytes each;
- section 2: 3 records, 8 bytes each;
- section 3: 3 records, 28 bytes each;
- section 4: 2 mesh-definition records, 24 bytes each;
- section 5: 11 bone-name pointer records;
- section 6: 2 material-name pointer records;
- section 7: 2 metadata records;
- sections 8, 9, 10: empty arrays in this model subtype.
The decoded hair-high skeleton has 11 named bones. The validated section-0 group data supplies mesh palettes, not a demonstrated parent-index table.

## Corresponding hair-d cross-check
For players 1080, 2137, 3214, and 881, the corresponding hair-d file decodes as WESYS and has:
- 2 section-0 records;
- 1 geometry record;
- 1 mesh-definition record;
- 2 bone-name pointer records;
- 1 material-name pointer record;
- 2 metadata records;
- no records in the optional locator array.
Player 922's hair-d file does not match the currently recognised WESYS marker and is not decoded by this check.

The hair-d subset therefore does not provide a matching 11-bone hierarchy table. Its reduced two-bone layout is a lower-detail model variant, not evidence for the missing parent links of hair-high.

## Search for an independent hierarchy source in this extraction
The run-6 CPK extraction inventory contains per-player face/hair model files, DDS textures, MTL files, and FACE XML. No standalone SKL, FMDL, or FTEX files are listed in the extracted per-player asset inventory. Therefore this artifact does not currently supply an independent skeleton hierarchy file that can be cross-checked against the 11 named hair-high bones.

## Matrix evidence boundary
The 11 hair-high 3x4 matrix records remain finite and rigid under the previously documented row-orthonormal/determinant checks. Four shared neck/head-base matrices and seven slightly varying facial matrices are observed. These properties alone cannot determine:
- which bone is the parent of another;
- whether each matrix is local or model-space;
- whether it is a bind matrix, inverse bind matrix, or engine transform;
- the matrix multiplication order or coordinate convention.

A guessed hierarchy or guessed inverse would risk plausible-looking but incorrect deformation, so no hierarchy is synthesized.

## Gate status
- Hair-high 11-bone list and mesh palettes: CONFIRMED.
- Hair-high root arrays contain a demonstrated parent-index hierarchy: NOT ESTABLISHED.
- Hair-d supplies an equivalent 11-bone hierarchy: NO; sampled decodable files expose a reduced two-bone list.
- Standalone SKL/FMDL hierarchy source in run-6 per-player extraction: NOT PRESENT IN INVENTORY.
- Matrix role and parent-child semantics: UNRESOLVED.
- Diagnostic GLB with skinned deformation: BLOCKED pending hierarchy/matrix reference.
- Production decoder or runtime integration: NOT APPROVED.

## Next validation
1. Search the broader release assets or a known-good PES skeleton database for a matching 11-bone hair/face hierarchy, keeping the source path and version.
2. If an external skeleton is found, compare exact bone names, order, parent links, bind matrices, and coordinate convention before reuse.
3. Otherwise, seek an engine-generated bind-pose reference or known-good in-game capture to test candidate matrix semantics.
4. Keep geometry-only inspection separate from skinned deformation; do not fabricate parent links or export a misleading skinned GLB.
