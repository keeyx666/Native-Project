# PHASE296 — DT CPK FACE v19 Section-6 Two-Stage Material Pointer Resolution

## Scope

FACE-only, read-only re-evaluation of section-6 material references using the two complete decoded v19 samples in the PHASE286 probe artifact. This phase explicitly corrects the absolute-target notation error in PHASE294–295: decimal 188,668 is `0x2E0FC`, not `0x2E15C`. The previous absolute target labels were wrong; the raw payload bytes and relative values are rechecked here.

## Samples and decode

- CPK 068 / player 3214: WESYS wrapper + zlib decode succeeds; payload length 188,848 (`0x2E1B0`).
- CPK 094 / player 881: WESYS wrapper + zlib decode succeeds; payload length 188,848 (`0x2E1B0`).

Both decoded payloads begin with `MODEL` and version 19.

## Stage 1 — section-6 reference base

The big-endian word at header offset `0x34` differs by sample:

| Sample | Header word at 0x34 | Derived section-6 base (+0x18) |
|---|---:|---:|
| Player 3214 | 0x2DC7C | 0x2DC94 |
| Player 881 | 0x2DC6C | 0x2DC84 |

Adding each sample's four section-6 relative values to its derived base resolves all four mesh entries to the same four consecutive locations:

| Mesh | Player 3214 relative | Player 881 relative | Resolved location in both |
|---:|---:|---:|---:|
| 0 | 0x468 | 0x478 | 0x2E0FC |
| 1 | 0x46C | 0x47C | 0x2E100 |
| 2 | 0x470 | 0x480 | 0x2E104 |
| 3 | 0x474 | 0x484 | 0x2E108 |

The +0x10 relative-value delta between samples is exactly cancelled by the -0x10 change in the derived base. This explains why the resolved locations are stable. The formula is validated against these two samples only; it is not yet a universal rule for all FACE versions or packages.

## Stage 2 — material-name offset table

At the four resolved locations, the payload contains four big-endian 32-bit values:

| Mesh | Resolved table entry | Stored value |
|---:|---:|---:|
| 0 | 0x2E0FC | 0x1C |
| 1 | 0x2E100 | 0x27 |
| 2 | 0x2E104 | 0x33 |
| 3 | 0x2E108 | 0x48 |

A common candidate string-pool base is `0x2E0F0`. Adding the stored values resolves to:

| Mesh | String target | Null-terminated string |
|---:|---:|---|
| 0 | 0x2E10C | `face_phong` |
| 1 | 0x2E117 | `eyelash_mat` |
| 2 | 0x2E123 | `eyeocclusion_lambert` |
| 3 | 0x2E138 | `head_phong` |

The four strings are present at the calculated locations in both decoded payloads. This provides a concrete two-stage interpretation: section-6 relative reference → four-entry offset table → material-name string pool.

## Corrections to prior audit wording

- PHASE294's decimal/hex pair `188668 (0x2E15C)` was incorrect. The correct conversion is `188668 (0x2E0FC)`.
- PHASE295's claimed raw-word inspection at `0x2E15C–0x2E168` therefore inspected the wrong locations for the section-6 material table. Its statements about those locations being material record targets must not be used.
- The correct resolved table range is `0x2E0FC–0x2E10B`, and its values are offsets into the string pool beginning at `0x2E0F0`.
- The raw section-6 relative values and sample-specific base values are retained as rechecked observations.

## Validation boundary

Verified locally for both complete model payloads:
- wrapper and zlib decode to exact payload length;
- section-6 base derived as header word at 0x34 plus 0x18;
- four relative references resolve to 0x2E0FC, 0x2E100, 0x2E104, 0x2E108;
- four table words resolve through base 0x2E0F0 to the four exact material strings;
- all reads and null-terminated strings are in-bounds.

Not established:
- whether this base formula applies to other FACE versions or all 29 candidate packages;
- complete section-6 record grammar beyond these four entries;
- geometry buffers, vertex/index counts, stride, or topology;
- runtime material/texture selection behavior.

## Outcome

The two-stage material-name reference path is now resolved for the two complete v19 FACE samples. The prior absolute-target typo is explicitly corrected here rather than silently carried forward. No source assets were modified. CI was not run (documentation-only audit). GLB export remains **BLOCKED**. PR #3 remains untouched and unmerged.
