# PHASE303 — DT CPK FACE v19 Root Section Array Grammar and Bounds

## Scope

Read-only structural validation of the two complete FACE-high MODEL payloads (CPK 068/player 3214 and CPK 094/player 881) from the PHASE286 artifact. This phase re-reads the decoded bytes and reconciles them with `x360-model-structure.json`. It records root section-array grammar and exact extents only; no section is assigned a geometry meaning without proof.

## Decode gate

Both WESYS wrappers decode strictly:
- decoded length: 188,848 bytes (`0x2E1B0`);
- zlib EOF: true;
- no unused data or unconsumed tail;
- MODEL magic present.

## Root directory grammar

The root directory is reproducible in both samples:

- root array header at `0x18`;
- header fields: marker/value `0x0C`, entry count `11`, entry width `4`;
- 11 big-endian section-relative pointer entries begin at `0x24`;
- each section pointer resolves to a 12-byte array header at `pointer + 0x18`;
- array header fields are `0x0C`, record count, record width;
- records begin at `pointer + 0x24`.

For every non-empty section, the end calculation `records_start + count × record_width` is in-bounds. The same directory arithmetic is valid in both samples.

## Section extent matrix

| Section | Pointer (3214) | Pointer (881) | Count | Record width | Record start | Record end (exclusive) |
|---:|---:|---:|---:|---:|---:|---:|
| 0 | 0x38 | 0x38 | 5 | 4 | 0x5C | 0x70 |
| 1 | 0xADC | 0xADC | 4 | 20 | 0xB00 | 0xB50 |
| 2 | 0x2DB28 | 0x2DB28 | 5 | 8 | 0x2DB4C | 0x2DB74 |
| 3 | 0x2DBC8 | 0x2DBB8 | 6 | 28 | 0x2DBEC / 0x2DBDC | 0x2DC94 / 0x2DC84 |
| 4 | 0x2DC7C | 0x2DC6C | 4 | 24 | 0x2DCA0 / 0x2DC90 | 0x2DD00 / 0x2DCF0 |
| 5 | 0x2DE08 | 0x2DE08 | 40 | 4 | 0x2DE2C | 0x2DECC |
| 6 | 0x2E0D8 | 0x2E0D8 | 4 | 4 | 0x2E0FC | 0x2E10C |
| 7 | 0x2E154 | 0x2E154 | 2 | 4 | 0x2E178 | 0x2E180 |
| 8 | 0x2E12C | 0x2E12C | 0 | 4 | 0x2E150 | 0x2E150 |
| 9 | 0x2E138 | 0x2E138 | 0 | 4 | 0x2E15C | 0x2E15C |
| 10 | 0x2E144 | 0x2E144 | 0 | 16 | 0x2E168 | 0x2E168 |

Section 6 is the four-entry material-name offset table already resolved in PHASE296. Sections 8–10 have zero records in these samples. Section 0's five values are `0x20, 0x210, 0x22C, 0x248, 0x264` in both samples.

## Cross-sample record invariants

- Section 0's five 32-bit values match exactly.
- Section 1's four 20-byte records match exactly.
- Section 2 has five 8-byte records; the first word in each record varies between the two player samples.
- Section 3 has six 28-byte records with the same repeated byte pattern in these samples.
- Section 4 has 40 four-byte records; its full extent is bounded in both samples.
- Section 5's four offsets match exactly and resolve to the four MTL material names.
- Section 6's two offsets match exactly.
- The section pointer for section 3 and section 4 shifts by -0x10 in player 881; the resolved record extents remain in-bounds.

## Geometry interpretation boundary

Section 1 has four 20-byte records, matching the four material slots in count, but count equality is not proof that these are mesh descriptors. Section 2, section 3, and section 4 are recorded only by count, width, bytes, and bounds. No vertex/index buffer, topology, position attribute, or mesh-to-material mapping is inferred from these arrays.

This phase provides a safe root-array reader contract for the two complete samples. It is not yet a geometry decoder and cannot authorize GLB export.

## Outcome

- Root array header and 11-entry pointer directory: validated on both complete samples.
- All 11 section headers and declared record extents: in-bounds.
- Section 5 material-name offset table: consistent with PHASE296.
- Geometry semantics: unresolved.
- Original assets unchanged; CI not run (local structural audit and documentation only).
- GLB export remains **BLOCKED** pending verified geometry buffer/attribute/index interpretation.
- PR #3 untouched and unmerged.
