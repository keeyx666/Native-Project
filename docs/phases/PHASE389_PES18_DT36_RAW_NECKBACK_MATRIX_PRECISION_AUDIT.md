# PHASE389 — PES18 DT36 Raw dsk_neckback Matrix Precision Audit

Date: 2026-12-25  
Repository: keeyx666/Native-Project  
Source audit branch: `KeeyX-PES-New` (selectively integrated into `KeeyX-Claude`)

## Objective

Resolve whether the systematic dsk_neckback discrepancy reported by PHASE388 was introduced by the MODEL parser's seven-decimal presentation rounding, by the SKL inverse calculation, or by the actual source payloads.

This phase preserves the original 7-decimal `values` output for compatibility while retaining the exact decoded binary32 values from the MODEL payload for all subsequent comparisons. It does not broaden numeric tolerances or infer runtime transform semantics.

## Source identity and repeatable samples

Two decoded MODEL files were rechecked from the previous verified dt36 nested-CPK evidence:

| MODEL | Decoded bytes | SHA-256 |
|---|---:|---|
| `100117/face_high_x360.model` | 188,720 | `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7` |
| `100148/face_high_x360.model` | 188,800 | `1c713cf2b0f729bea3219b15f3315a0b1641f2c434730f1c2c93ec1cd8dd3944` |

Both SHA-256 values match the corresponding `decoded_model_sha256` values in the previously completed full dt36 structural census. They are therefore exact decoded payloads already associated with the pinned dt36 source, not arbitrary similarly named files.

The reference skeleton is the exact PES18 dt32 `common/character1/model/character/body/body.skl` source pinned and parsed in PHASE386. Its decoded SHA-256 is `e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a`.

## Exact raw MODEL payload

For both independently hashed samples, the raw 12-component big-endian binary32 matrix associated with `dsk_neckback` is identical:

```text
[ 0.0, 0.0, -1.0,  0.04433158040046692,
  0.0, 1.0,  0.0, -1.6203490495681763,
  1.0, 0.0,  0.0,  0.00003227574052289128 ]
```

The 48-byte payload for this sample begins at decoded MODEL offset 944. Its exact hex bytes are:

```text
0000000000000000bf8000003d359508
000000003f80000000000000bfcf6799
3f800000000000000000000038075fd0
```

The `dsk_neckback` record in the exact dt32 `body.skl` has index 35 and parent index -1. Its preserved raw 12-float payload is:

```text
[  2.4608689273009077e-06,  2.2636999347014353e-05,  1.0,
   3.690000085043721e-06,  -6.65745403694018e-07,       1.0,
  -2.2636999347014353e-05,  1.6203490495681763,       -1.0,
  -6.656896971435344e-07,  2.460883933963487e-06,  0.044333308935165405 ]
```

The numeric inverse of this SKL payload is compared against the raw MODEL binary32 values. The signed difference below is MODEL minus inverse(body.skl), using the existing row-major 3x4 comparison convention and rounded to 12 decimal places for report display:

```text
[-0.000002460869,  0.000000665745,  0.000000000000,
 -0.000002807265, -0.000022637001,  0.000000000513,
  0.000000665690, -0.000000030260,  0.000000000518,
  0.000022636998, -0.000002460884, -0.000000604998]
```

The largest component difference is at zero-based index 4 (row 2, column 1), approximately `2.26370009736e-5`; the corresponding component at zero-based index 9 (row 3, column 2) is approximately `2.26369976971e-5`.

## Finding

The dsk_neckback discrepancy is **not explained solely by the parser's seven-decimal rounding**. Both model samples contain exact binary32 zeros at the two small off-diagonal positions, while the separately sourced body.skl payload and its inverse contain small non-zero values at those positions.

The source values are very close, but they are not byte-identical or numerically identical. This is consistent with a small systematic precision/canonicalization difference or distinct authored transform payloads. The evidence does not identify which explanation is correct.

The seven-decimal field remains for compatibility. The parser now additionally emits `raw_float32_values`; the dt36 structural census retains it for the seven common body anchors; and the inverse-SKL comparison prefers raw binary32 values, explicitly labels rounded-value fallback, and records signed per-component differences and row/column labels.

## Full 5,019-model raw-float batch result

The corrected dt36 workflow completed successfully on commit `4d3d780b9aab5b84ee953aff7a08684e5ed25085` (run 51713015275). It re-downloaded and verified the pinned dt36 and dt32 source CPKs, decoded all MODEL candidates, extracted and parsed the exact body.skl, and regenerated the full face/body crosswalk with raw MODEL float32 values.

| Measure | Result |
|---|---:|
| MODEL candidates | 5,019 |
| Models with validated structure | 5,009 |
| Models with body-anchor matrix comparisons | 5,009 |
| Same-name body-anchor matrix comparisons | 23,391 |
| Exact numeric equalities | 0 |
| Comparisons within 1e-5 | 20,051 |
| Comparisons within 1e-4 | 23,391 |
| Comparisons within 1e-3 | 23,391 |

All 23,391 rows report `model_matrix_value_source=raw_float32_values`; no rounded fallback was used in this fresh batch. The maximum absolute difference remains approximately `2.2637001e-5`.

The raw per-component profile confirms that every one of the 3,340 `dsk_neckback` comparisons has the same full signed-difference vector. Exactly two components exceed 1e-5 in all 3,340 rows:

| Row-major component | Maximum absolute difference | Rows over 1e-5 |
|---|---:|---:|
| row_2_col_1 | 0.000022637001 | 3,340 |
| row_3_col_2 | 0.000022636998 | 3,340 |

The remaining ten dsk_neckback components are all below 1e-5. Every other anchor component is also below 1e-5; the largest non-neckback component maximum is approximately `1.342674e-6` on `sk_head`.

The batch output therefore confirms the focused sample result across the full set of available dsk_neckback matrix comparisons. It removes parser-output rounding as an explanation for this repeated pattern. It still does not decide whether the two assets contain a deliberate canonicalization difference, independently authored reference transforms, or a format-specific rule.

Artifact: GitHub Actions artifact `pes18-dt36-nested-cpk-directory-inventory`, ID `17818969744`, from run `51713015275`.

## Validation and interpretation guardrails

- The comparison continues using the existing `1e-5`, `1e-4`, and `1e-3` thresholds. No tolerance was widened.
- Numeric comparison thresholds are evaluated before the report rounds displayed values.
- The updated tests verify that raw MODEL values survive the structural summary and that the matrix crosswalk prefers them over rounded values.
- Component labels are report labels for a row-major 3x4 numeric comparison. They do not establish an engine's semantic matrix layout.
- The samples do not prove whether either source stores local, global, bind, inverse-bind, or render-space transforms.
- No source values are modified, normalized, or substituted.
- No face skeleton, animation clip, GLB, roster identity, Android runtime asset, or `.Xsave` is promoted by this phase.

## Remaining gate

The numeric correspondence audit is now complete at the full dt36 batch level. The next remaining tasks are to identify the exact PES18 X360 face skeleton and decode a genuine animation clip; PHASE390 records dt13 as the highest-priority package family to inspect after the exact X360 source is available.

`animation_tracks_mapped`, `posed_deformation_validated`, `all_model_transform_spaces_verified`, and `production_asset_approved` remain false.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively mirrored from `KeeyX-PES-New`; its sources are the pinned direct PES18 Release CPK assets identified in the phase. The phase report and source-run artifact IDs are retained as provenance, not claimed as new target-branch results. Only the dedicated CI workflow runs on `KeeyX-Claude` can establish a fresh reproduction here. No source archive, extracted user game image, split archive, third-party patch, or unverified payload has been imported by this integration. The evidence remains diagnostic/read-only: it does not authorize production GLB/APK, player registry, roster, or career-save changes.
