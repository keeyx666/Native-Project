# PHASE309 — DT CPK FACE Vertex/Index/Mesh Relationship Gate

## Scope

Continue from PHASE308 without re-decoding earlier sections. This phase evaluates whether the established section-1 candidate windows and section-4 cross-references prove a vertex stream, index stream, mesh range, or a linkage between them. Scope is DT CPK FACE v19 only. Body Global is excluded. All work is read-only against original model/CPK assets.

Reference baseline: `main` at `6d42a0ccc3a3b9012b3bde983548cfbc89ce7e81`.

## PHASE308 facts carried forward

Two complete FACE-high samples were accepted by the strict WESYS and v19 section grammar:

- CPK 068 / player 3214 — decoded payload SHA-256 `7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1`.
- CPK 094 / player 881 — decoded payload SHA-256 `7fda26bc86b63a8c88f515e7b2c56b35068582429eb8d8a3845bc3b76f427f79`.

Each decoded payload is exactly 188,848 bytes. Section 1 has four 20-byte records. Its C candidate starts are `0x084C`, `0x08A0`, `0x08F0`, and `0x0940`. Each pointer begins an in-bounds 80-byte window with 20 finite big-endian float32 values. The gaps after those windows are 4, 0, and 0 bytes.

Section 4 has four 24-byte records. Its field-0 relative targets resolve to `0x0B0C`, `0x0B38`, `0x0B64`, and `0x0B90`. Field 1 resolves to four 16-byte finite-float windows at `0x085C`, `0x086C`, `0x087C`, and `0x088C`, exactly C0 + 16, +32, +48, and +64. Field 5 resolves to four 12-byte finite-float windows; these are inside the C3 window and have a 12-byte stride. Field 2 resolves to finite-float windows but does not have a cross-sample invariant stride. Field 3 resolves to four contiguous raw 32-bit words per sample; the values have not been assigned semantics.

Section 5 resolves to 40 unique bone-name strings. Section 6 resolves to four material-name strings. These string tables establish names and counts, not the geometry stream layout or a record-to-material binding.

## Vertex / index / mesh relationship audit

| Candidate evidence | Directly established | Not established |
|---|---|---|
| C0–C3 | Four bounded 80-byte windows; 20 finite float32 values per window | Vertex attribute identity, vertex count, interleaving, or buffer ownership |
| Section-4 field 1 | Four contiguous 16-byte finite-float windows within C0 | Whether each 16-byte group is a vertex, matrix, or another record |
| Section-4 field 5 | Four contiguous 12-byte finite-float windows within C3 | Whether triplets are positions, normals, or another vector; no vertex-array count |
| Section-4 field 3 | Four consecutive raw u32 target words per sample | Whether values are counts, flags, IDs, or offsets |
| Section-4 field 0 | Four in-bounds relative targets | Whether each target begins a mesh descriptor or any particular mesh structure |
| Section 6 | Four material names; PHASE296 resolves mesh slots 0–3 to those names in two complete samples | Does not link any mesh to a vertex/index range |
| B1 candidate | Only 28 bytes precede the known section-1 root header | No independent index-buffer extent or index count |
| A2 candidate | Points at `0x0AFC`, inside the section-1 root header | Cannot be treated as an independent geometry buffer |
| B3 candidate | In-bounds start at `0x0C44` | No next-target end bound in the current pointer set |

### Index-range check

The B1 pre-header region `0x0AD8–0x0AF3` contains 28 bytes, or 14 big-endian u16 values. That is a bounded observation only. A2 begins at `0x0AFC`, which is the section-1 record-width word in the known root header. The nearest-target interval therefore crosses a structural header and cannot be promoted to a 36-byte index buffer.

No independently established vertex count exists. Consequently, the 14 u16 values cannot be validated as indices: there is no proven index count, topology, restart convention, or vertex-range upper bound. Treating them as indices would be an unsupported semantic assignment.

### Mesh and material linkage

Section-4 record count and section-6 material count matching is not, by itself, proof of a mapping. However, PHASE296 independently rechecked the two-stage section-6 reference path in both complete samples and supports mesh indices 0–3 mapping to material slots 0–3 and their four names. This material association does not identify the section-4 records as mesh descriptors and does not link any mesh to a vertex/index range.

## Count, stride, and buffer-bound conclusions

- Complete payload size: 188,848 bytes in both accepted samples.
- Section-1 C candidate windows: 4 × 80 bytes, all in-bounds; starts and 4/0/0-byte inter-window gaps match.
- Section-4 field 1: 4 × 16-byte windows, 16-byte stride, bounded and finite; cross-referenced into C0.
- Section-4 field 5: 4 × 12-byte windows, 12-byte stride, bounded and finite; contained in C3.
- Section-4 field 2: 4 bounded 16-byte windows; first target delta differs between the two samples, so no shared stride is accepted.
- Section-4 field 3: 4 consecutive 4-byte targets per sample; raw u32 only.
- Section-4 field 0: 4 relative targets per sample; target bytes are bounded, semantics remain unknown.
- B1: 28 bytes before the known root header; the following bytes are header data.
- A2: overlaps the known root header.
- B3: no safe end bound from the current target set.
- No independently proven vertex count, index count, index component type, topology, or mesh-to-vertex/index range. Mesh-to-material slot/name association is supported for the two complete PHASE296 samples only.

## Audit-tool correction

The PHASE307 pointer audit helper previously retained the pre-PHASE308 arithmetic partition beginning at `0x0850`. That was stale after PHASE308 established that the four section-1 C pointers themselves begin the 80-byte windows and section-4 field 1 cross-references offsets within C0. The helper and its synthetic fixture have now been aligned to the PHASE308 window starts `0x084C`, `0x08A0`, `0x08F0`, and `0x0940`. The report now measures the 4/0/0-byte gaps after the 80-byte windows instead of presenting a shifted partition as the preferred candidate.

This correction changes only audit code and test fixtures. It does not rewrite, normalize, or export any model or CPK asset.

## Gate decision

**VERTEX/INDEX/MESH DECODER: BLOCKED. GLB EXPORT: BLOCKED.**

The observed float groups and pointer windows are not enough to prove vertex/index/mesh relationships. Next evidence must independently establish at least one vertex count and one index count, the index component type and topology, a bounded buffer end for each stream, and a verifiable mesh record that references those ranges. The proposed counts and ranges must then be cross-checked across additional complete FACE samples before any decoder or GLB exporter is enabled.

No Body Global reference was used. Original assets remain unchanged. PR #3 remains untouched and unmerged. CI/build status is not claimed by this phase.


## PHASE311 follow-up

The relationship gate recorded here was unresolved at the time of PHASE309. PHASE311 now proves mesh-to-geometry, mesh-to-material, vertex/index counts, uint16 index bounds, and per-mesh packed buffer ranges for the two strictly complete FACE-high v19 samples. The 27 incomplete/unsupported samples remain outside that proof.
