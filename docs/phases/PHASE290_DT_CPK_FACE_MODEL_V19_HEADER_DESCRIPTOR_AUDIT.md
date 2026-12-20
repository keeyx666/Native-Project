# PHASE290 — DT CPK FACE MODEL v19 Header Descriptor Cross-Sample Audit

## Scope

Read-only continuation of PHASE288–289. FACE only; no Body Global work. The two complete WESYS/MODEL v19 samples remain player 3214 (CPK 068) and player 881 (CPK 094). Both decode to exactly 188,848 bytes (0x2E1B0). No source asset was modified and no GLB was produced.

## Method

- Re-read the original extracted model wrappers from the PHASE286 probe artifact.
- Strictly decompressed the zlib payload after the 16-byte WESYS wrapper.
- Inspected the big-endian 32-bit words in the model header and the referenced in-payload locations.
- Compared the same ranges across both decoded samples.
- Treated numeric offsets as candidate references only; no undocumented field was assigned a semantic name.

## Findings

### 1. Shared leading header layout

Both samples begin with the same bytes and big-endian values through the header descriptor area:

| Offset | Value | Observation |
|---|---:|---|
| 0x00 | `MODE` | Four-byte magic |
| 0x04 | 0x4C | Shared 32-bit header word |
| 0x08 | 0x10 | Shared 32-bit word |
| 0x0C | 0x13 | Shared 32-bit word |
| 0x10 | 0x20 | Shared 32-bit word |
| 0x18 | 0x0C | Shared 32-bit word |
| 0x1C | 0x0B | Shared 32-bit word |
| 0x20 | 0x04 | Shared 32-bit word |
| 0x24 | 0x38 | Shared 32-bit word |

The table is descriptive, not a decoded specification.

### 2. Candidate pointer words and descriptor targets

The ten big-endian words at 0x28–0x4C previously recorded in PHASE289 remain in-bounds for both samples. The first eight are monotonically increasing through 0x3C, while the final three at 0x40–0x4C point backward relative to 0x3C. This confirms that treating the header words as a simple sequential section-offset list would be unsafe.

A separate compact descriptor region begins at 0x50. The shared words are:

- 0x50 = 0x0C
- 0x54 = 0x05
- 0x58 = 0x04
- 0x5C = 0x20
- 0x60 = 0x210
- 0x64 = 0x22C
- 0x68 = 0x248
- 0x6C = 0x264

All four values at 0x60–0x6C are 4-byte aligned and point inside the decoded payload. Their target locations contain repeated big-endian word patterns, including the value 0x07 and the value 0x01 in the inspected sample. The evidence supports recording these as four in-bounds descriptor targets, but does not yet establish whether they are stream tables, attribute descriptors, or another record family.

### 3. Repeated target pattern

The four targets 0x210, 0x22C, 0x248, and 0x264 are separated by 0x1C bytes. Their local words form a recurring pattern in the 3214 sample. This is a stronger structural observation than merely finding isolated offsets, but it is not enough to infer the record's field meanings or a vertex/index layout.

### 4. Tail metadata remains distinct from geometry proof

The previously inventoried tail candidate ranges contain recognizable material labels, texture-related names, skeleton/bone labels, and compact numeric tables. The presence of those strings supports identifying metadata-bearing regions, but does not establish that any preceding candidate span is a vertex buffer or index buffer.

## Cross-sample status

| Check | Player 3214 | Player 881 |
|---|---|---|
| WESYS wrapper + zlib EOF | Pass | Pass |
| Decoded length | 188,848 | 188,848 |
| Leading header words through 0x24 | Match | Match |
| Four descriptor targets at 0x60–0x6C | In-bounds | In-bounds |
| Candidate pointer words 0x28–0x4C | In-bounds | In-bounds |
| Full section grammar established | No | No |
| Vertex count / index count / stride established | No | No |

The two samples differ in several pointer values and metadata bytes, so byte identity beyond the common header prefix must not be assumed.

## Validation boundary

This phase establishes bounded observations only. It does **not** establish:
- semantic names for the header fields;
- whether the four target tables describe vertex attributes;
- vertex or index counts;
- vertex stride, component formats, or attribute offsets;
- mesh-to-buffer ranges;
- a safe geometry decoder.

No parser implementation or GLB conversion is authorized by this evidence. The next audit must correlate descriptor targets with independent FACE samples and validate any proposed count/stride arithmetic against exact byte spans before assigning geometry semantics.

## Outcome

- Header descriptor observations: documented.
- Cross-sample in-bounds checks: locally verified against the two decoded model payloads.
- Original CPK/model assets: unchanged.
- CI: not run for this documentation-only audit.
- GLB export: **BLOCKED** pending proven section grammar and geometry validation.
- PR #3: untouched and unmerged.
