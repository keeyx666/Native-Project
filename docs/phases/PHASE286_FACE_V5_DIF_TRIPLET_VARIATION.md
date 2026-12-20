# PHASE286 — FACE v5 DIF Triplet Variation Inventory

## Scope

Characterize how the 33 fixed-width three-float records vary across the 29 player DIF payloads. Component indices are neutral byte-layout labels (0, 1, 2), not coordinate axes or semantic attributes. This is statistical inspection only.

Workflow:
https://github.com/keeyx666/Native-Project/actions/runs/50562796514

Artifact: `keeyx-face-cpk-probe`, ID `17340265341`.

Report artifact:
- `keeyx-face-cpk-probe`, ID `17339926503`
- `dt-cpk-face-dif-v5-structure.json`

## Per-component variation

There are 33 × 29 = **957** values for each component index.

| Component index | Unique float values | Minimum | Maximum | Mean | Negative values |
|---:|---:|---:|---:|---:|---:|
| 0 | 911 | -0.01213455 | 0.01772296 | 0.00293043 | 258 |
| 1 | 940 | -0.02284199 | 0.01993691 | -0.00083261 | 490 |
| 2 | 826 | -0.01029779 | 0.00897490 | -0.00014998 | 500 |

No component value was exactly zero in the 957-value sample for any component index. These statistics do not identify units, coordinate orientation, or intended use.

## Per-record-slot variation across players

For each of the 33 record slots, the three-float tuple was compared across all 29 samples:

- **24/33** slots have 29 distinct tuples.
- **8/33** slots have 28 distinct tuples.
- **1/33** slot has 27 distinct tuples.
- Every DIF has a unique SHA-256 hash (29/29), despite repeated tuples in a small number of individual slots.

This confirms substantial per-player variation in the triplet-record group while preserving a consistent fixed-width layout. It does not establish the semantic identity of any slot.

## Opaque header-word variation

The 16 raw 32-bit words spanning bytes `0x08–0x47` were compared without interpreting them as floats or named fields:

- The first three words (`0x08`, `0x0C`, `0x10`) are byte-identical to one another within **29/29** samples; each has 13 unique raw values across the sample set.
- Words at `0x14` and `0x20` are all-zero in **29/29** samples.
- The word at `0x18` is zero in 19/29 samples; `0x1C` in 27/29; `0x24` in 20/29; `0x28` in 28/29; `0x3C` in 27/29.
- Words at `0x2C`, `0x30`, `0x34`, and `0x38` each have 29 distinct raw values across the 29 samples.

These are raw-byte repetition counts only. No type or meaning is assigned to these header words.

## Constant block group

The six 32-byte blocks retain the exact observed pattern `(0, 0, 0, 1, 1, 1, 0, 0)` across all 29 samples. They remain unclassified; no transform/bone/axis meaning is assigned.

## Implementation and tests

Extended:
- `tools/pes_model/dt_cpk_face_dif_v5_structure.py`

Added:
- Per-component min/max/mean, unique-value, zero and negative counts.
- Per-slot unique tuple counts and all-samples-unique flags.
- Regression coverage ensuring aggregate statistics use neutral component labels and report duplicate tuples correctly.

The bounded DIF validator, raw header-word inventory, and all seven DIF-specific regression tests passed in Face CPK workflow run **#50562796514**. The report confirms 29/29 valid DIF payloads.

## Gate status

DIF v5 structure and per-player numeric variation are now characterized, but semantic interpretation and exact pairing to model data remain unproven. The FACE MODEL and core texture readiness gates are unchanged. GLB export remains blocked.

## Integrity

Read-only analysis. No original CPK/model/DDS/MTL/DIF bytes modified. No Body Global reference, no guessed semantic labels, and no GLB exported.
