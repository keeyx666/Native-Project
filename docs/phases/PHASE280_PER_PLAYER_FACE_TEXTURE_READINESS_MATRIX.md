# PHASE280 — Per-Player FACE Texture Readiness Matrix

## Scope

Aggregate strict DDS validation results by player folder and by the texture names referenced in the recovered FACE material definitions. A texture is marked ready only when its WESYS segment reaches zlib EOF, exactly matches its declared decoded size, and its DDS header and DXT mip payload length validate.

Source:
- DDS validation workflow: https://github.com/keeyx666/Native-Project/actions/runs/50559830288
- Artifact: `keeyx-face-cpk-probe`, ID `17339040481`
- 29 player folders, 203 DDS files with aligned WESYS headers.

## Per-texture readiness

| Texture | Present packages | Valid DDS | Status |
|---|---:|---:|---|
| `face.dds` | 29 | 18 | 11 incomplete |
| `face_normal.dds` | 29 | 0 | 22 incomplete, 7 zlib errors |
| `face_specular_roughness.dds` | 29 | 11 | 14 incomplete, 4 zlib errors |
| `eye_occlusion.dds` | 29 | 0 | 6 incomplete WESYS segments; 23 no aligned WESYS header |
| `hair_col.dds` | 29 | 21 | 3 incomplete DDS streams, 2 zlib errors; five files also contain complete XML metadata segments |
| `hair_spe.dds` | 29 | 21 | 8 incomplete |
| `hair_parts_col.dds` | 26 | 1 | 24 incomplete, 1 zlib error |
| `hair_parts_spe.dds` | 26 | 1 | 25 incomplete |

## Player-level readiness

- Complete core face texture set (`face.dds`, `face_normal.dds`, `face_specular_roughness.dds`, `eye_occlusion.dds`): **0/29 players**.
- Complete base hair texture pair (`hair_col.dds` and `hair_spe.dds`): **21/29 players**.
- Complete hair-parts texture pair (`hair_parts_col.dds` and `hair_parts_spe.dds`): **1/29 players**, player folder `2137`.

The valid `hair_col.dds` and `hair_spe.dds` sets are identical: players `1080`, `1102`, `1628`, `1971`, `2131`, `2137`, `2311`, `2337`, `2379`, `2828`, `3214`, `3800`, `855`, `865`, `866`, `881`, `892`, `920`, `923`, `924`, and `934`.

The valid `face.dds` set contains 18 players:
`1080`, `1628`, `1971`, `2131`, `2137`, `2311`, `2379`, `2828`, `3214`, `3800`, `855`, `865`, `866`, `881`, `892`, `920`, `924`, and `934`.

## Automation added

Added:
- `tools/pes_model/dt_cpk_face_texture_readiness.py`
- `tools/pes_model/tests/test_dt_cpk_face_texture_readiness.py`

The Face CPK Extraction Probe workflow now emits `dt-cpk-face-texture-readiness.json` and tests the classification of valid DDS, incomplete streams, zlib errors, no WESYS header, and complete non-DDS metadata segments.

The automated readiness matrix completed successfully in:
https://github.com/keeyx666/Native-Project/actions/runs/50560472899

The generated `dt-cpk-face-texture-readiness.json` confirms the 29-player counts above:
- core face texture set ready: 0/29;
- base hair texture pair ready: 21/29;
- hair-parts texture pair ready: 1/29.

The workflow also passed all five readiness-classification regression tests.

## Gate status

No sampled player has a complete core face texture set. This keeps full face material preview and GLB export blocked, even for the two models whose mesh/material pointer tables were parsed. The 21 complete hair base pairs are useful partial assets, but they do not make the face model complete.

## Integrity

No texture replacement, repair, padding, mip regeneration, or fallback synthesis. Original assets unchanged. No Body Global reference. No GLB exported.
