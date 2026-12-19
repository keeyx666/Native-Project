# KeeyX Phase 160 — PES SKL Record-Table Preflight

## Result

The supplied `New Body Global Model v11` archive was inspected directly. A repeatable read-only parser was added at `tools/pes_model/skl_record_preflight.py`.

All seven external SKL files pass the observed record-table checks:

| SKL file | Records | Unique names | Root records |
|---|---:|---:|---:|
| `body.skl` | 175 | 175 | 82 |
| `boots.skl` | 4 | 4 | 4 |
| `face.skl` | 49 | 49 | 45 |
| `hand_l.skl` | 24 | 24 | 9 |
| `hand_r.skl` | 24 | 24 | 9 |
| `referee_f_close.skl` | 2 | 2 | 1 |
| `referee_flag.skl` | 7 | 7 | 1 |
| **Total** | **285** | **285** | **151** |

## Observed record layout

For all seven supplied files, the following structural interpretation is internally consistent:

1. The first 12 bytes contain four little-endian unsigned 32-bit values: header-size marker (12), record count, record size (56), and the absolute start offset of the name-string table.
2. The fixed-size record table begins at byte 12 and ends exactly at the declared name-table offset.
3. Each 56-byte record contains an absolute 32-bit name-string offset, a signed 32-bit parent index, and twelve 32-bit floating-point values.
4. Every referenced name is in bounds, null-terminated, non-empty ASCII, and unique within its file.
5. Every parent index is either -1 or a valid record index; all parent chains are acyclic.
6. All twelve-float payloads in every record contain finite values.

## What this phase establishes

- The external SKL record-table boundary and name-offset layout are now parsed rather than relying only on printable-token scanning.
- Parent indices are validated as a coherent acyclic directed hierarchy for the seven supplied files.
- The parser retains each record's raw twelve-float payload for later controlled transform analysis.

## What remains unverified

- The semantic layout/order of the twelve floats (matrix orientation, row/column convention, translation placement).
- Whether those values are local transforms, global transforms, or another bind-pose representation.
- Coordinate basis, handedness, unit scale, and transform composition order.
- Exact mapping from FMDL embedded bone indices and mesh-local bone-group indices to SKL record indices.
- Bind-pose equivalence and glTF inverse-bind matrices.
- FTEX pixel decoding and shader/material translation.

**Gate:** SKL record structure and parent/name table validation = PASS for the seven supplied files. Transform semantics and FMDL-to-SKL joint mapping = NOT VERIFIED. Skinned GLB export and runtime player integration remain blocked.

## Next controlled step

Compare the named parent hierarchy and raw transform payloads against a trusted PES skeleton reference or a known-good model import. Then prove one representative skinned mesh (preferably `arm.fmdl` with `body.skl`) end-to-end, including joint mapping, weights, inverse binds, and a material/texture. Do not assign this source to Master League player records until that proof passes.

## Tool

- `tools/pes_model/skl_record_preflight.py` — read-only SKL header, record, name, parent, cycle, and finite-float validation.
