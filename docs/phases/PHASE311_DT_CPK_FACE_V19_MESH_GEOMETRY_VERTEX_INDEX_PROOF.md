# PHASE311 — DT CPK FACE v19 Mesh / Geometry / Vertex / Index Proof

## Scope

Read-only structural audit of the two complete FACE-high v19 samples available in the PHASE310 CPK probe artifact:

- CPK 068 / player 3214 — decoded payload SHA-256: 7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1.
- CPK 094 / player 881 — decoded payload SHA-256: 7fda26bc86b63a8c88f515e7b2c56b35068582429eb8d8a3845bc3b76f427f79.

Both WESYS streams strictly decode to 188,848 bytes and identify MODEL version 19. The other 27 of 29 discovered face_high_x360.model files remain incomplete or unsupported by the strict wrapper/EOF gate and are not used to promote geometry claims.

No Body Global data was used. Source CPK/model assets remain read-only. No GLB was exported.

## Important correction to PHASE308 pointer arithmetic

PHASE308 incorrectly resolved section-4 field 0 relative to the start of each individual mesh record. The correct owner is the section-4 mesh-array stream base.

For player 3214, the section-4 stream base is 0x2DC94; for player 881 it is 0x2DC84. Applying each signed field-0 displacement to that base resolves the four mesh records to geometry records at:

- mesh 0 -> 0x0B00
- mesh 1 -> 0x0B14
- mesh 2 -> 0x0B28
- mesh 3 -> 0x0B3C

These are exactly the four 20-byte records in the section-1 geometry array. This is a direct pointer relationship, not a same-count inference.

The signed field-3 displacement in each mesh record, also relative to the section-4 stream base, resolves to the corresponding section-6 material-name record:

- mesh 0 -> 0x2E0FC -> slot 0 -> face_phong
- mesh 1 -> 0x2E100 -> slot 1 -> eyelash_mat
- mesh 2 -> 0x2E104 -> slot 2 -> eyeocclusion_lambert
- mesh 3 -> 0x2E108 -> slot 3 -> head_phong

The section-4 field-0 addresses previously listed as 0x0B0C, 0x0B38, 0x0B64, and 0x0B90 are therefore superseded. The corrected geometry-record starts are 0x0B00, 0x0B14, 0x0B28, and 0x0B3C.

## Correction to the earlier section-4 candidate-base crosswalk

The 0x7F0 candidate base used in PHASE308 was not the owning base for the section-4 mesh records. It must not be applied to mesh fields 1, 2, 3, or 5. The section-4 mesh-array stream base is the origin for these offsets.

Correct mesh-record field roles are: field 0 = signed geometry pointer; field 1 = bone-group pointer-array offset; field 2 = annotation-array offset; field 3 = signed material pointer; field 4 = section-10 relative pointer; field 5 = auxiliary/unknown-data array offset. The earlier 0x085C-, 0x089C-, 0x0C58-, and 0x094C-series targets attributed to those fields in PHASE308 are retired as pointer claims.

## Geometry descriptor chain

The section-1 geometry stream base is 0x0AF4 in both samples. Each geometry record contains:

1. marker = 1
2. relative vertex-set array offset
3. relative face-descriptor array offset
4. reserved/unknown word = 0
5. relative auxiliary/misc array offset

Each vertex-set array contains one record pointing to a vertex-field array. The vertex-field array declares an 8-byte extension header, a 20-byte record width, and a field count. Each field record provides a relative buffer offset, datum type, datum format, vertex count, and reserved word.

Each face-descriptor array contains one 24-byte record. The descriptor identifies a relative index-buffer start, marker 1, format 1 (uint16), face-vertex/index count, LOD count, and LOD offset. Both samples use LOD count 0, so the full declared index stream is audited.

## Proven per-mesh geometry

The following results are identical in both complete samples.

| Mesh | Material | Vertices | Indices | Triangles | Index range |
|---:|---|---:|---:|---:|---:|
| 0 | face_phong | 1,374 | 8,070 | 2,690 | 0–1,373 |
| 1 | eyelash_mat | 134 | 312 | 104 | 0–133 |
| 2 | eyeocclusion_lambert | 40 | 138 | 46 | 0–39 |
| 3 | head_phong | 630 | 3,474 | 1,158 | 0–629 |
| **Total** | **4 material slots** | **2,178** | **11,994** | **3,998** | **All in range** |

The index format is 16-bit unsigned big-endian, with a 2-byte element stride. Every index is within its corresponding mesh's vertex range. Each index count is divisible by three, supporting triangle-list interpretation for these samples.

## Vertex attribute layouts

Field offsets below are absolute decoded-payload addresses. Every field count matches its mesh vertex count. Float fields were checked for finite values.

| Mesh | Attribute | Format | Stride | Bytes |
|---:|---|---|---:|---:|
| 0 | position, normal, bitangent, tangent | tripleFloat32 | 12 each | 16,488 each |
| 0 | uv0 | doubleFloat32 | 8 | 10,992 |
| 0 | boneIndices | quadInt8 | 4 | 5,496 |
| 0 | boneWeights | quadFloat32 | 16 | 21,984 |
| 1 | position | tripleFloat32 | 12 | 1,608 |
| 1 | uv0 | doubleFloat32 | 8 | 1,072 |
| 1 | boneIndices | quadInt8 | 4 | 536 |
| 1 | boneWeights | quadFloat32 | 16 | 2,144 |
| 2 | position | tripleFloat32 | 12 | 480 |
| 2 | uv0 | doubleFloat32 | 8 | 320 |
| 2 | boneIndices | quadInt8 | 4 | 160 |
| 2 | boneWeights | quadFloat32 | 16 | 640 |
| 3 | position, normal, bitangent, tangent | tripleFloat32 | 12 each | 7,560 each |
| 3 | uv0 | doubleFloat32 | 8 | 5,040 |
| 3 | boneIndices | quadInt8 | 4 | 2,520 |
| 3 | boneWeights | quadFloat32 | 16 | 10,080 |

## Exact packed buffer ranges

All 26 attribute/index ranges (22 vertex-attribute ranges plus four index ranges) are in-bounds and non-overlapping. Within each mesh, the attribute streams and index stream form one exactly contiguous packed range:

| Mesh | Packed range | Bytes |
|---:|---:|---:|
| 0 | 0x0F6C–0x1E660 | 120,564 |
| 1 | 0x1E660–0x1FDC0 | 5,984 |
| 2 | 0x1FDC0–0x20514 | 1,876 |
| 3 | 0x20514–0x2DB40 | 54,828 |

The four ranges are adjacent with no gap or overlap. The complete packed geometry/index span is 0x0F6C–0x2DB40.

## Reproducibility and implementation

Added:

- tools/pes_model/dt_cpk_face_v19_mesh_geometry_audit.py
- tools/pes_model/tests/test_dt_cpk_face_v19_mesh_geometry_audit.py

The audit strictly validates the 16-byte WESYS wrapper, compressed/decoded lengths, zlib EOF, MODEL v19, root section directory, section array bounds, mesh-to-geometry pointers, mesh-to-material pointers, vertex-field count/format/stride/buffer bounds, finite float data, uint16 index bounds, packed-range contiguity, and cross-mesh non-overlap.

Local run against the 29-file probe archive:
- 29 model files discovered.
- 2 strictly complete models audited successfully.
- 27 rejected by the strict complete-wrapper gate (25 do not have a supported byte-zero WESYS wrapper; 2 have incomplete zlib streams).
- Both complete models: 4/4 mesh mappings, 4/4 material mappings, 2,178 vertices, 3,998 triangles, 26/26 bounded non-overlapping ranges.

The five new regression tests pass locally, including invalid index, incorrect material pointer, and a gap in a mesh's packed range.

## Gate decision

- Mesh -> geometry mapping: PROVEN for both complete samples.
- Mesh -> material slot/name mapping: PROVEN for both complete samples.
- Vertex count and attribute stride: PROVEN for both complete samples.
- Index count, uint16 type, triangle-list count, and per-mesh index bounds: PROVEN for both complete samples.
- Per-mesh packed buffer ranges: PROVEN, contiguous and non-overlapping.
- Generalization to the 27 incomplete samples: NOT CLAIMED.
- Skin-index remapping, bone-group semantics, inverse-bind matrices, deformation, UV/material texture correctness, and final visual parity: STILL OPEN.
- GLB export: BLOCKED pending the remaining skinning/material/visual validation gates.
- Original assets: UNCHANGED.
- PR #3: untouched and unmerged.


## PHASE312 follow-up

PHASE312 resolves each mesh bone-group pointer, validates all active local influence indices against the group size, and checks per-vertex weight sums. Matrix spaces, inverse-bind semantics, and animated deformation remain open.
