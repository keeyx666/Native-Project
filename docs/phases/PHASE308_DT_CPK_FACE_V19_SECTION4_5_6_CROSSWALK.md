# PHASE308 — DT CPK FACE v19 Section-4/5/6 Crosswalk

## Scope and samples

Read-only crosswalk of root sections 4, 5 and 6 against the four section-1 target families in the two complete FACE-high v19 samples:

- CPK 068 / player 3214 — raw model SHA-256: \`5bbc7aaff076ae515dc085ae2e0cac837860a569709171c2f73b03647758e677\`; decoded payload SHA-256: \`7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1\`.
- CPK 094 / player 881 — raw model SHA-256: \`b5c2ea8ce6a703d79b149a654977a62085ab8051932e6462840237227a03dcb9\`; decoded payload SHA-256: \`7fda26bc86b63a8c88f515e7b2c56b35068582429eb8d8a3845bc3b76f427f79\`.

Both wrappers pass strict size and zlib EOF checks. Both decoded payloads are 188,848 bytes and declare MODEL version 19. Root section-array count is 11.

## Section 5 and section 6: string-table crosswalk

Section 5 contains 40 four-byte offsets. Resolving each offset relative to the section-5 array base yields 40 unique, printable, NUL-terminated bone-name strings. Both samples have the same ordered list. The list begins:

- \`sk_chest\`
- \`sk_neck\`
- \`sk_head\`
- \`dsk_clavicle_l\`
- \`dsk_clavicle_r\`

The remainder includes facial rig names such as brow, eyelid, nose, cheek, and lip entries. The full ordered list is emitted in the JSON report.

Section 6 contains four four-byte offsets. Resolving them relative to the section-6 array base yields the same four unique material names in both samples:

1. \`face_phong\`
2. \`eyelash_mat\`
3. \`eyeocclusion_lambert\`
4. \`head_phong\`

This is direct string-pointer resolution, not an inferred name mapping. PHASE311 later resolves each section-4 mesh record's material pointer directly to its corresponding section-6 material-name record; see PHASE311 for the verified mapping.

## Section 4: four 24-byte records and target crosswalk

Section 4 contains four 24-byte records in both models. The original field-0 calculation in this phase used the wrong origin (the individual record start). PHASE311 corrects the origin to the section-4 mesh-array stream base. With that owning base, the four signed field-0 displacements resolve to geometry-record starts 0x0B00, 0x0B14, 0x0B28, and 0x0B3C, respectively. The same corrected base resolves field 3 to section-6 material records 0x2E0FC, 0x2E100, 0x2E104, and 0x2E108. See PHASE311 for full geometry, index, and material validation.

The other cross-referenced fields below use the candidate base \`0x7F0\` previously observed at \`0x270\`. They are reported by raw field position; no semantic names are assigned.

### Field 1: four 16-byte finite-float windows

Both samples resolve field 1 to the same locations:

\`0x085C, 0x086C, 0x087C, 0x088C\`

The target stride is exactly 16 bytes. Each 16-byte window contains four finite big-endian float32 values. These locations are exactly C0 + 16, +32, +48, and +64, where C0 is the first section-1 C candidate at \`0x084C\`. Thus section 4's four records cross-reference four contiguous 16-byte windows inside the first 80-byte C candidate window.

### Field 2: finite-float windows, no cross-sample stride rule

Player 3214 targets:

\`0x089C, 0x08C8, 0x08F4, 0x0920\`

The deltas are 44, 44, 44 bytes.

Player 881 targets:

\`0x089C, 0x08D8, 0x0904, 0x0930\`

The deltas are 60, 44, 44 bytes.

Each target has a bounded 16-byte window containing four finite float32 values. The different first delta means a common 44-byte stride cannot be asserted across the two samples. These are pointers to observed numeric windows, not a proven packed array.

### Field 3: four contiguous raw 32-bit words

Player 3214 targets:

\`0x0C58, 0x0C5C, 0x0C60, 0x0C64\`

Player 881 targets:

\`0x0C68, 0x0C6C, 0x0C70, 0x0C74\`

Each sample has four consecutive 4-byte target words. The second sample's target group is shifted by 16 bytes. The audit records raw u32 values only; it does not reinterpret the values as counts, flags, or offsets.

### Field 5: four contiguous 12-byte finite-float windows

Player 3214 targets:

\`0x094C, 0x0958, 0x0964, 0x0970\`

Player 881 targets:

\`0x095C, 0x0968, 0x0974, 0x0980\`

Both samples have an exact 12-byte stride and four bounded records of three finite big-endian float32 values each. All four records lie inside the final C candidate's 80-byte window, which begins at \`0x0940\). The target group in player 881 is shifted by 16 bytes relative to player 3214. The record count and stride are established; the meaning of the three values is not.

## Refinement of the PHASE307 candidate-C partition

The four C pointers are:

\`0x084C, 0x08A0, 0x08F0, 0x0940\`

Each pointer begins an 80-byte window containing 20 finite float32 values (five 16-byte groups). The gaps between these 80-byte windows are:

\`4, 0, 0\` bytes.

PHASE307 tested a mathematically possible 4-byte-shifted partition beginning at \`0x0850\`. PHASE308 adds a stronger cross-reference: section-4 field 1 points exactly to \`0x085C–0x088C\`, the four 16-byte groups after the first 16-byte group in the C0 window beginning at \`0x084C\`. Therefore the C0 pointer itself is retained as the window start; the 4-byte shift is not adopted as the record boundary.

## What is established and what is not

Established in both complete samples:

- Section 5 resolves to 40 identical ordered bone-name strings.
- Section 6 resolves to four identical ordered material-name strings.
- Section 4 has four 24-byte records.
- Section-4 field 1 cross-references four contiguous 16-byte finite-float windows in C0.
- Section-4 field 5 cross-references four contiguous 12-byte finite-float windows in C3.
- Section-4 field 2 references finite-float windows, but its target deltas are not invariant across samples.
- Section-4 field 3 references four contiguous raw 32-bit words, with a 16-byte sample shift.
- All resolved reads are bounded by the 188,848-byte decoded payload.

Not established:

- Whether any float window is position, normal, tangent, UV, matrix, morph, or another attribute.
- The precise mesh-to-geometry and mesh-to-material mapping was not established at the time of PHASE308; PHASE311 later proves these relationships.
- Whether field-5 triplets are vertex positions or any other specific geometry attribute.
- Skin weights or bone-index stream layout.
- A safe complete geometry decoder or a valid GLB export.

## Implementation and validation

Added a read-only parser and seven regression tests. The parser strictly checks the WESYS wrapper, MODEL version, root section directory, exact section record counts and widths, string bounds and uniqueness, field target bounds, finite float windows, and the 16-byte/12-byte target spacing invariants. Unsupported or incomplete models are reported as rejected rather than decoded partially.

The local regression suite passes 7/7 tests. The source models and CPK archives remain unchanged. GitHub Actions verification is pending. GLB export remains **BLOCKED** until vertex/index semantics and mesh/material linkage are independently proven. PR #3 remains untouched and unmerged.


## PHASE311 correction notice

The section-4 field-0 pointer origin and the earlier four target addresses in this document were corrected by PHASE311. Treat PHASE311 as authoritative for mesh-to-geometry pointers, mesh-to-material pointers, vertex counts, index buffers, and packed mesh ranges. The remaining section-4 field-1/2/3/5 numeric-window observations above remain byte-level observations only and are not promoted to geometry attributes by this correction.


## PHASE311 correction notice

The section-4 field-0 pointer origin and the earlier four target addresses in this document were corrected by PHASE311. Treat PHASE311 as authoritative for mesh-to-geometry pointers, mesh-to-material pointers, vertex counts, index buffers, and packed mesh ranges. The remaining section-4 field-1/2/3/5 numeric-window observations above remain byte-level observations only and are not promoted to geometry attributes by this correction.
