# PHASE297 — DT CPK FACE High Model 29-Package Completeness Triage

## Scope

FACE-only audit of all 29 `face_high_x360.model` entries in the PHASE286 probe inventory. The purpose is to establish which samples can safely validate the v19 section-6 material-pointer rule from PHASE296. No Body Global data, source asset edits, parser implementation, or GLB export.

## Population result

The inventory contains 29 FACE high-model candidates:

| Classification | Count | Meaning |
|---|---:|---|
| Complete WESYS/MODEL stream | 2 | zlib EOF true and decoded length equals declared length |
| Incomplete WESYS/MODEL stream | 25 | MODEL magic present, but zlib EOF false and/or decoded length short |
| zlib error | 2 | Decompression fails before a complete MODEL payload is available |
| **Total** | **29** | |

The two complete samples are:
- CPK 068 / player 3214 — decoded 188,848 bytes.
- CPK 094 / player 881 — decoded 188,848 bytes.

These remain the only two complete FACE high-model payloads in this artifact. PHASE296's section-6 base formula is therefore validated on two samples, not on all 29.

## Wrapper-offset distribution

The inventory reports these wrapper header offsets:

| Wrapper header offset | Count |
|---:|---:|
| 0 | 4 |
| 4096 | 22 |
| 8192 | 3 |
| **Total** | **29** |

All 29 entries report that the declared compressed-size field equals file size minus 16, including entries where the wrapper begins at offset 4096 or 8192. For those nonzero wrapper offsets, the measured zlib payload is shorter than the declared compressed size by exactly the prefix length (4096 or 8192). This is an observed inventory arithmetic pattern, not proof that the prefix is valid compressed input or should be fed to zlib.

The two complete samples both have wrapper header offset 0, declared compressed bytes equal actual zlib payload bytes, zlib EOF true, and exact decoded-length agreement.

## Failure profile

The 25 incomplete entries all decode far enough to expose the `MODEL` magic, but do not reach zlib EOF and do not match the declared decoded length. The two zlib-error entries fail decompression. No incomplete payload is promoted to a valid v19 model merely because its initial bytes resemble a valid header.

This distinction matters for section-6 validation: a truncated model can contain a plausible header and material table while omitting later referenced bytes. Such a sample cannot be used to certify full pointer bounds or a complete string pool.

## Section-6 validation eligibility

| Candidate set | Count | Eligible to validate complete section-6 resolution? |
|---|---:|---|
| Complete FACE high models | 2 | Yes, within the limits of PHASE296 |
| Incomplete FACE high models | 25 | No |
| zlib-error FACE high models | 2 | No |

No additional independent complete FACE high-model sample was recovered from this artifact. The 27 non-complete candidates remain useful for future recovery/packaging diagnostics, but not for declaring the section-6 grammar universal.

## Decision

- PHASE296 two-stage material-name resolution remains locally verified for players 3214 and 881 only.
- The 29-package audit does not expand that validation population beyond two.
- Nonzero wrapper offsets correlate with a declared-size/payload-length discrepancy equal to the prefix length; the cause is not established here.
- No truncation workaround or synthetic padding is authorized.
- The next useful step is to recover or re-extract intact FACE high-model payloads from their original CPK sources, preserving exact source boundaries, then rerun strict wrapper/zlib and section-6 checks.

Original assets unchanged. CI not run (documentation-only audit). GLB export remains **BLOCKED**. PR #3 untouched and unmerged.
