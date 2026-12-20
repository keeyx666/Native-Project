# PHASE310 — DT CPK FACE v19 Descriptor-Linked 48-Byte Region Audit

## Scope and source

FACE-only continuation from PHASE309. This phase uses the archived PHASE probe artifact `keeyx-face-cpk-probe` (artifact ID `17340265341`) and rechecks prefix-local evidence in all 29 extracted `face_high_x360.model` entries. It does not use Body Global.

Artifact ZIP SHA-256:
`6256ae80face6a014e44eff48032033edb21993bbc689241d60c54e3dbcc60f9`.

Original CPK/model files were read only. No asset was rewritten, normalized, or exported.

## Strict-stream versus prefix-local population

The 29 entries divide as follows:

| Classification | Count | Use in this phase |
|---|---:|---|
| Strict complete WESYS streams | 2 | Complete sample evidence, subject to full payload bounds |
| Incomplete WESYS streams with the inspected prefix available | 25 | Prefix-local observations only |
| zlib errors after an inspected prefix was recovered | 2 | Prefix-local observations only |
| **Total prefix regions bounded** | **29** | Descriptor and 0x7F0–0x9E0 region can be read |

The two complete samples remain CPK 068/player 3214 and CPK 094/player 881. The other 27 are not promoted to complete models. Chunked inflation retained bytes emitted before the truncation/error boundary; all 29 recovered prefixes extend beyond `0x9E0`. The two zlib-error cases are CPK 018 and CPK 071; their errors occur after enough output has been recovered to inspect this prefix region.

The prefix-local claims below are therefore reproducible across 29 extracted entries, but they do not certify the missing tails or complete model grammar of the 27 incomplete streams.

## Descriptor directory and record targets

The eight big-endian words at `0x50–0x6F` are identical in all 29 prefix regions:

`0x0C, 0x05, 0x04, 0x20, 0x210, 0x22C, 0x248, 0x264`.

All four target windows are 28 bytes and remain within each recovered prefix. Their seven-word records are byte-identical across all 29 entries:

| Target | Seven big-endian words |
|---|---|
| `0x210` | `07, 01, 8C0, 07, 01, 8F0, 07` |
| `0x22C` | `01, 920, 07, 01, 950, 07, 01` |
| `0x248` | `980, 07, 01, 9B0, 07, 01, 10` |
| `0x264` | `01, 0C, 02, 7F0, 01, 21, 10` |

The first three records therefore repeat six exact target values:
`0x8C0, 0x8F0, 0x920, 0x950, 0x980, 0x9B0`.
The fourth also retains the `0x7F0` reference. This confirms that the six 48-byte group starts and their descriptor references are not isolated coincidences in only the two complete samples.

## Six 48-byte groups: numeric shape

Each of the six target windows is exactly 48 bytes, divided into three 16-byte cells. Each cell decodes as four big-endian float32 values.

For each cell, the Euclidean norm of the first three float32 components was calculated. Across all six groups and all 29 prefix regions:

- 6 groups × 3 cells = 18 XYZ triplets per model.
- 29 × 18 = 522 XYZ triplets inspected.
- All 522 norms are within 0.002 of 1.0.
- Observed minimum norm: `0.9999999466569091`.
- Observed maximum norm: `1.0000000538943439`.

The fourth float component varies and is retained in the machine-readable audit report. The 48-byte groups contain highly regular unit-length XYZ triplets. This is evidence of structured vector-like records, but it does not identify whether they are normals, basis vectors, tangent data, transform rows, or another engine-specific structure.

The six groups are **not classified as vertex records**. Their count of six is not a vertex count, and the 48-byte spacing is not declared to be a vertex stride.

## B1 candidate recheck

The 28-byte prefix-local interval `0x0AD8–0x0AF3` contains the same 14 big-endian u16 values in all 29 recovered prefixes:

`0, 0, 0, 0, 9, 3, 4, 7, 1, 2, 8, 0, 5, 6`.

The following word at `0x0AFC` is `0x00000014`, which belongs to the already identified section-1 root header. This confirms the 28-byte interval boundary, but does not establish that the 14 values are an index buffer. No independent vertex count, index count, topology, restart rule, or mesh range is available to validate them as indices.

## Mesh-to-material correction carried forward

PHASE309 was conservative to the point of understating the available material evidence. PHASE296 corrected the absolute-target typo from PHASE294–295 and rechecked the two complete payloads. Its two-stage section-6 resolution is:

1. Sample-specific base = big-endian header word at `0x34` + `0x18`.
2. Four relative entries resolve to `0x2E0FC`, `0x2E100`, `0x2E104`, and `0x2E108`.
3. Their stored offsets, relative to string-pool base `0x2E0F0`, resolve to `face_phong`, `eyelash_mat`, `eyeocclusion_lambert`, and `head_phong`.

Thus the parsed section-6 provenance supports mesh indices 0–3 mapping to material slots 0–3 in the two complete samples. This is a mesh-to-material association only. It does not connect any of the six 48-byte groups or the B1 interval to a mesh's vertex/index ranges. The corrected PHASE296 addresses supersede the erroneous absolute-address labels in PHASE294–295.

## Count, stride, and bounds result

| Item | Verified result | Semantic status |
|---|---|---|
| Descriptor directory | 8 words, identical across 29 prefixes | Structural |
| Descriptor target records | 4 × 28 bytes, identical across 29 prefixes | Structural |
| Referenced groups | 6 × 48 bytes, each in prefix bounds | Structural |
| Group subdivision | 3 × 16-byte cells per group | Structural |
| XYZ triplets | 522 total; all unit-length within tolerance | Vector-like numeric pattern only |
| B1 interval | 14 × u16 in 28 bytes, identical across 29 prefixes | Not proven indices |
| Section-6 mesh/material mapping | 4 mesh slots to 4 material names in 2 complete samples | Supported by PHASE296 provenance |
| Vertex count / index count | Not established | Blocked |
| Index type / topology | Not established | Blocked |
| Mesh vertex/index range | Not established | Blocked |
| 48-byte group ownership | Not established | Blocked |

## Implementation

Added a read-only prefix-aware audit helper and regression tests. It:
- locates the observed wrapper offsets;
- inflates in chunks and preserves only bytes actually emitted before any truncation or zlib error;
- distinguishes strict complete models from incomplete prefix-only observations;
- requires strict size/EOF/no-trailing-data checks before marking a model complete;
- verifies the descriptor directory, 28-byte target records, six 48-byte group bounds, XYZ norm pattern, and B1 u16 sequence;
- never assigns geometry semantics or exports GLB.

The helper and tests are committed on `main`. CI has not been run for these commits, so no CI/test success is claimed here.

## Gate decision

**PREFIX-STRUCTURE CORRELATION: ADVANCED. VERTEX/INDEX/MESH GEOMETRY DECODER: BLOCKED. GLB EXPORT: BLOCKED.**

The six 48-byte groups are now correlated across all 29 available prefixes, and their vector-like numeric structure is reproducible. That evidence does not establish vertex records or an index stream. The next required proof is an independently bounded mesh descriptor that links a known vertex count and vertex range to a known index count, component type, topology, and index range. Until that is found and cross-validated on complete FACE models, no geometry decoder or GLB export is authorized.

Body Global was not used. Original assets remain unchanged. PR #3 remains draft and unmerged. CI/build success is not claimed.
