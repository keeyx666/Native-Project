# PHASE316 — DT CPK FACE v19 Bone Hierarchy and Transform-Space Evidence Audit

## Scope

Read-only continuation of PHASE312–315 on the two strictly complete FACE-high v19 payloads (CPK 068/player 3214 and CPK 094/player 881). The audit examines the decoded root section directory, sections 0–10, the 40-name bone table, and the 40 type-7 matrix records.

No Body Global data was used. No source asset was modified. No GLB was emitted. The probe archive contains only the 29 FACE model files; it does not contain the referenced DDS, MTL, or XML texture package, so this phase does not claim texture recovery.

## Section inventory relevant to hierarchy

Both complete samples expose the same 11-entry root section directory. The relevant structures are:

- Section 0: five relative pointers. Its first nested array resolves to 40 type-7 transform records, each one 48-byte / twelve-float record.
- Section 2: five 8-byte records. Each record contains a relative pointer and a zero-valued second word. The pointers resolve to printable null-terminated strings in the local section payload (material/face-related labels), not to parent-bone indices.
- Section 3: six 28-byte records. Across both complete samples, every record has the same observed word pattern: three leading zero words, three words with value 2, and a trailing zero word. No field in these records resolves to a parent-bone index or an explicit parent pointer under the tested section-relative and absolute interpretations.
- Section 5: 40 unique printable bone names.
- Section 4: four mesh records and their previously proven mesh-to-bone-group pointers.
- Sections 8–10: empty arrays in both samples.

Section 3 record addresses shift slightly between the two payloads because the section-4 stream differs in size, but the six record contents are identical. The audit does not assign undocumented semantics to the three value-2 fields.

## Bone order and transform records

The 40 bone names and 40 matrix records are index-aligned structurally: the section-0 matrix array has 40 entries and the section-5 name array has 40 entries. The names include the structural neck/head bones and facial deformation names such as jaw, brow, eyelid, nose, cheek, and lip entries.

All 40 matrices in each sample remain finite and pass the PHASE313 3x3 basis checks (unit row lengths, near-zero pairwise row dots, determinant near +1). This is evidence of a regular orthonormal basis, not proof of the matrix's semantic space.

The fourth value in each 3x4 row is retained as raw data. Its coordinate meaning is not labeled translation in this phase. Neither matrix inversion nor parent-child composition is attempted.

## What this audit establishes

- The two complete samples have a 40-entry ordered bone-name table.
- They have a corresponding 40-entry ordered collection of finite 3x4 transform records.
- The parsed section inventory does not expose an explicit parent index, parent pointer, or hierarchy array in the records examined.
- Section 3's six fixed-width records do not currently provide a validated hierarchy mapping.
- Section 2 pointers resolve to strings and are not accepted as hierarchy links.
- Mesh-local bone groups and active influence indices remain valid as documented in PHASE312.

## What remains unproven

This phase does **not** prove that the file format has no hierarchy elsewhere, nor does it establish:

- whether the 40 matrices are bind, inverse-bind, local, model-space, or another transform class;
- whether the name order itself defines a parent order;
- parent-child relationships or evaluation order;
- the semantic meaning of the fourth matrix components;
- row-vector versus column-vector multiplication convention;
- correct animated deformation in a renderer;
- final visual/material parity.

A validated hierarchy source or an independently known animated reference is still required before skinning matrices can be exported safely.

## Gate decision

- Root section directory and relevant section record bounds: PASS for both complete samples.
- Forty bone names and forty finite transform records: CONFIRMED.
- Explicit parent hierarchy mapping: NOT FOUND in the parsed records; format-wide absence NOT PROVEN.
- Matrix space / inverse-bind semantics: OPEN.
- Animated deformation: OPEN.
- Texture payload readiness and rendered material parity: OPEN; the PHASE310 probe archive contains model files only.
- GLB export: STILL BLOCKED.
- Original assets: UNCHANGED.
- PR #3: untouched and unmerged.
