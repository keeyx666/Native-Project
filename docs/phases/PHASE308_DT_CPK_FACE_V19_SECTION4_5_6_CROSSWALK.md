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

### Retirement of the old field-1/2/3/5 candidate-base targets

The earlier calculations in this section applied candidate base 0x7F0 to mesh-record fields 1, 2, 3, and 5. PHASE311 establishes that this is not the owning base for section-4 mesh records. Relative mesh-record offsets must be resolved from the section-4 mesh-array stream base.

The correct field roles are:

- field 0: signed relative pointer to the corresponding section-1 geometry record;
- field 1: relative offset to the mesh bone-group pointer array;
- field 2: relative offset to the mesh annotation array;
- field 3: signed relative pointer to the corresponding section-6 material-name record;
- field 4: relative section-10 pointer (zero in these samples);
- field 5: relative offset to an auxiliary/unknown-data array.

Consequently, the previously listed 0x085C-series, 0x089C-series, 0x0C58-series, and 0x094C-series addresses are retired as section-4 pointer targets. They were produced by applying a non-owning base and must not be used as mesh-buffer or geometry cross-references. The raw numeric bytes remain present, but their earlier pointer attribution is invalid. PHASE311 documents the corrected geometry and material pointer arithmetic; bone-group and annotation payloads require their own follow-up audit.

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
- The earlier section-4 field-1/2/3/5 candidate-base cross-references were invalidated by PHASE311 and are not accepted as pointers.
- Section-4 field 0 and field 3 resolve to geometry and material records when based on the owning mesh-array stream.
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

The section-4 field-0 pointer origin and the earlier four target addresses in this document were corrected by PHASE311. Treat PHASE311 as authoritative for mesh-to-geometry pointers, mesh-to-material pointers, vertex counts, index buffers, and packed mesh ranges. The earlier field-1/2/3/5 candidate-base pointer attributions above are invalid and retired. PHASE311 identifies their correct owning section base and field roles; follow-up phases must audit the bone-group and auxiliary payloads from those corrected pointers.


## PHASE311 correction notice

The section-4 field-0 pointer origin and the earlier four target addresses in this document were corrected by PHASE311. Treat PHASE311 as authoritative for mesh-to-geometry pointers, mesh-to-material pointers, vertex counts, index buffers, and packed mesh ranges. The remaining section-4 field-1/2/3/5 numeric-window observations above remain byte-level observations only and are not promoted to geometry attributes by this correction.
