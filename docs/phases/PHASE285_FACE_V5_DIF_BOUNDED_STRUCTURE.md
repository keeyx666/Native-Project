# PHASE285 — FACE v5 DIF Bounded Structural Inventory

## Scope

Read-only structural inventory of the Base64 `<dif>` payload embedded in each strictly decoded player `face.xml`. This phase identifies fixed-width record groups and offset boundaries from the 29 available samples. The 33-record group is described neutrally as three-float records; no geometric meaning is assumed. It does not assign domain semantics to fields, decode a model, or modify any asset.

Initial successful workflow:
https://github.com/keeyx666/Native-Project/actions/runs/50562119298

The neutral record labels and expanded raw-header/variation checks were subsequently validated in Face CPK workflow run **#50562796514** (success). The same commit's Native JVM and cloud `.Xsave` backend validation also passed in run **#50562796579**. The latest report confirms 29/29 structurally valid DIF payloads.

Artifact:
- `keeyx-face-cpk-probe`, ID `17339174519`
- Report: `dt-cpk-face-dif-v5-structure.json`

## Confirmed structure across all 29 samples

| Property | Result |
|---|---:|
| Strictly decoded `face.xml` files | 29 |
| DIF payloads accepted by bounded validator | 29/29 |
| Payload size | 960 bytes each |
| Magic / version | `FACE` / 5 |
| Unique DIF SHA-256 values | 29 |
| First record group | 33 × 16-byte records |
| Second record group | 6 × 32-byte blocks |
| Offset directory entries | 39 |
| Terminal sentinel | 4 zero bytes |

### Observed byte layout

- Bytes `0x00–0x07`: `FACE` magic and big-endian version 5.
- Bytes `0x08–0x47`: retained as uninterpreted header fields.
- `0x48`: big-endian count 33.
- `0x4C`: big-endian count 6.
- `0x50–0xE8`: 39 big-endian offsets; the first 33 address 16-byte records from `0xF0` through `0x2F0`, and the next six address 32-byte blocks from `0x300` through `0x3A0`.
- `0xEC–0xEF`: zero sentinel.
- `0xF0–0x2FF`: 33 records, each containing three finite big-endian float32 values followed by a zero 32-bit word. All 33 records pass these bounds and padding checks in every sample.
- `0x300–0x3BF`: six 32-byte blocks. Each block has the same observed eight-float pattern `(0, 0, 0, 1, 1, 1, 0, 0)`; all six blocks are byte-identical within each sample and across all 29 samples.

The six-block pattern is recorded as an observed constant only. It is not labelled as a transform, bone, axis, or other semantic object.

## Implementation and tests

Added:
- `tools/pes_model/dt_cpk_face_dif_v5_structure.py`
- `tools/pes_model/tests/test_dt_cpk_face_dif_v5_structure.py`

The validator checks exact payload size, magic/version, count fields, all 39 offsets, the zero sentinel, record bounds, finite float values, and record padding. Code/report terminology uses neutral `group_a_records` and `fixed_blocks` labels; earlier draft wording that could imply geometric points was removed. It refuses unknown layouts rather than attempting recovery.

Seven regression tests cover the observed layout, strict WESYS/XML/Base64 decode, size mismatch, offset corruption, non-finite float rejection, and changed constant-block reporting.

## CI verification

- Face CPK Extraction Probe run **#50562119298**: **success**.
- All six DIF-specific tests passed; the full Face CPK extraction/audit workflow completed successfully.
- Report result: **29/29 structurally valid**, zero rejected.
- Native unit tests and cloud `.Xsave` backend validation run **#50562119316**: **success**, on the same commit `0bc9ef7052452a51587e0a9545acbdeaad40a92c`.

## Gate status

This phase confirms the DIF v5 container layout but does not identify the semantic meaning of the 33 float triplets or the six constant blocks. DIF-to-model semantic pairing remains unproven. The separate FACE MODEL and core texture readiness gates remain unchanged; GLB export stays blocked.

## Integrity

Read-only inspection. Original CPK/model/DDS/MTL/DIF data unchanged. No Body Global reference, no speculative field naming, and no GLB export.
