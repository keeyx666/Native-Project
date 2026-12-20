# PHASE295 — DT CPK FACE v19 Section-6 Material Reference Arithmetic Audit

## Scope

FACE-only, read-only inspection of the two complete v19 model payloads from the PHASE286 probe artifact. This phase checks raw section-6 material-reference arithmetic and the nearby header table. No Body Global work, asset modification, parser implementation, or GLB export.

## Samples and strict decode

- CPK 068 / player 3214: decoded length 188,848 bytes; zlib EOF true.
- CPK 094 / player 881: decoded length 188,848 bytes; zlib EOF true.

Both payloads begin with `MODEL` and identify model version 19 in the existing probe.

## Header table observation

The big-endian words from 0x70 through 0x10C repeat this three-word pattern:

`0x07, 0x01, <target>`

The target values progress by 0x30, beginning at 0x260 and continuing through 0x470. The same sequence occurs at the same header offsets in both samples. This is an exact raw-byte observation; this phase does not assign semantic names to the three words or claim these are geometry descriptors.

The preceding words at 0x70–0x7C are `0x10, 0x28, 0x0C, 0x02` in both samples.

## Section-6 material references

The material provenance inventory reports four mesh records and four material-relative values per sample:

| Mesh | Player 3214 relative | Player 881 relative | Resolved slot | Material |
|---:|---:|---:|---:|---|
| 0 | 1128 (0x468) | 1144 (0x478) | 0 | `face_phong` |
| 1 | 1132 (0x46C) | 1148 (0x47C) | 1 | `eyelash_mat` |
| 2 | 1136 (0x470) | 1152 (0x480) | 2 | `eyeocclusion_lambert` |
| 3 | 1140 (0x474) | 1156 (0x484) | 3 | `head_phong` |

The four relative values in each sample are contiguous 4-byte steps. The player 881 values are exactly 16 bytes greater than the corresponding player 3214 values. This difference must be preserved; it is not safe to hardcode the relative values from one model for all FACE models.

The provenance parser resolves these records to the same four material-name slots in both samples. The four material names are also present as null-terminated strings in the model tail. The resolved slot/name association is cross-sample stable.

## Pointer arithmetic boundary

The provenance report provides resolved material pointer targets 0x2E15C, 0x2E160, 0x2E164, and 0x2E168 for both models. The raw 32-bit words at those locations are:

| Target | Player 3214 | Player 881 |
|---|---|---|
| 0x2E15C | 0x10 | 0x10 |
| 0x2E160 | 0x00 | 0x00 |
| 0x2E164 | 0x10 | 0x10 |
| 0x2E168 | 0x00 | 0x00 |

The raw words do not themselves contain the material-name strings; the names are stored earlier in the tail string region. Therefore the resolved target should be treated as a record/slot reference location, not as a direct string pointer.

This audit records the provenance parser's resolved targets and the bytes at those targets, but does not claim a complete section-6 binary grammar or independently prove the parser's base-pointer rule. The 16-byte cross-sample delta in the relative values is an explicit reason not to infer a single global base without further header/section context.

## Validation status

- Two model wrappers strictly decoded; both zlib streams reached EOF.
- Four material-relative values per sample are recorded.
- Relative values are contiguous 4-byte steps within each sample.
- Cross-sample relative-value delta is exactly +16 bytes.
- Provenance resolves both samples to the same four material slots and names.
- Raw target words were read directly from both decoded payloads.
- Complete section-6 field semantics and base-pointer rule: **not established**.
- Geometry count/stride/topology: **not established**.

## Decision

The section-6 material mapping is reproducible at the slot/name level, but its pointer arithmetic is not yet sufficiently specified for a standalone decoder. The next phase must identify the correct local base and record boundaries from section metadata, then verify the rule against additional complete FACE models. No geometry interpretation is inferred from the repeated header table.

Original assets unchanged. CI not run (documentation-only audit). GLB export remains **BLOCKED**. PR #3 untouched and unmerged.
