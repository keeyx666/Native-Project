# PHASE268 — Counted Bone-Name Offset Tables Across Model Families

## Source artifact
Direct inspection of decoded model files from CPK Inventory #36 artifact ID 17310596487. Source workflow: https://github.com/keeyx666/Native-Project/actions/runs/50489183982.

## Method
For each model, the final header-delimited section was selected using header words 14 and 15 (zero-based word indices 14 and 15). The candidate descriptor contains a big-endian u32 at section-relative byte 28, followed by that many big-endian u32 values beginning at section-relative byte 36. Each value `v` was tested as a relative string offset with target `section_start + 24 + v`. The target was accepted only if the bytes through the next NUL decode as ASCII and begin with `sk` or `dsk`.

## Results
| Model | Count at section byte 28 | Exact name offsets resolved |
|---|---:|---:|
| arm.model | 16 | 16 |
| arm_cap.model | 16 | 16 |
| arm_half.model | 14 | 14 |
| thigh_long.model | 7 | 7 |
| thigh_middle.model | 7 | 7 |
| thigh_short.model | 7 | 7 |
| facial.model | 33 | 33 |
| facial2d.model | No candidate table section | 0 |

All counted entries resolve exactly in the seven applicable models. The thigh models' last two names (`dsk_knee_l`, `dsk_knee_r`) lie immediately after the 112-byte table section, in the next header-delimited range; the offset target is still valid within the full model file.

## Important correction to PHASE267
PHASE267's arm counts (14/14/12) and facial count (15) were undercounts because the initial scan stopped at the end of the table section and did not include all declared entries or targets crossing into adjacent ranges. The full counted-table check yields 16/16/14 for arm variants and 33 for facial. PHASE267 should be read as a preliminary partial crosscheck, superseded by these complete counts.

## Tooling
Added `tools/pes_model/pes2018_model_string_offset_crosscheck.py` and connected it to `.github/workflows/pes2018-cpk-release-inventory.yml`. The script records all declared offsets, resolved names, and section hashes; it does not assign geometry semantics to unmatched values or other fields.

## CI status
The final counted-table scanner was verified by CPK Inventory #40, run ID `50489480848`, triggered by workflow wiring commit `4ba08fe8ecb2471c992003d8f42397547abef5b3`: https://github.com/keeyx666/Native-Project/actions/runs/50489480848. The run completed successfully and its `pes2018-cpk-inventory` artifact (ID `17310272117`) contains `reports/model-string-offset-crosscheck.json`. Direct inspection of that report confirms all seven declared tables resolve every entry (16, 16, 14, 7, 7, 7, and 33); `facial2d.model` has no candidate table section.

## Interpretation boundary
This strongly supports a counted relative string-offset table convention for bone-name strings across these model sections. It does not decode vertex buffers, indices, vertex attributes, skin weights, bind poses, or renderer-ready geometry. No GLB export or renderer integration is approved by this finding alone.
