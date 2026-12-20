# PHASE275 — FACE Texture DDS Header and Mip Payload Audit

## Scope

Inspect only independently complete WESYS segments from the retained 29-package nested CPK sample. A segment is eligible for DDS validation only when zlib reaches EOF and the decoded byte count exactly matches the WESYS declared output size. DDS dimensions, pixel format, and mip payload length are then parsed from the decoded bytes.

Source artifact:
- Face CPK Extraction Probe: https://github.com/keeyx666/Native-Project/actions/runs/50559468262
- Artifact `keeyx-face-cpk-probe`, ID `17338039108`
- Full WESYS inventory: 374 files and 380 segments.

## Direct artifact analysis

There are 78 strict-complete WESYS segments among files named `.dds`. Five are the XML materialset segment embedded at the beginning of `hair_col.dds` files, not DDS images. The remaining **73** segments contain valid DDS headers and exact DXT mip payload sizes.

All 73:
- begin with DDS magic;
- have a 124-byte DDS header and 32-byte pixel-format structure;
- declare non-zero dimensions;
- use DXT1 or DXT5;
- have a payload byte count exactly equal to the sum of all declared mip-level block sizes.

| Texture file | Complete valid DDS | Dimensions | Format | Mips |
|---|---:|---|---|---:|
| `face.dds` | 18 | 512×512 | DXT1 | 10 |
| `face_specular_roughness.dds` | 11 | 512×512 | DXT1 | 10 |
| `hair_col.dds` | 21 | 512×256 | DXT5 | 10 |
| `hair_spe.dds` | 21 | 256×128 | DXT1 | 9 |
| `hair_parts_col.dds` | 1 | 1024×256 | DXT5 | 11 |
| `hair_parts_spe.dds` | 1 | 512×128 | DXT1 | 10 |
| **Total** | **73** | | | |

The five `hair_col.dds` XML segments are intentionally excluded from the DDS image count.

## Texture files still unresolved

| Texture file | Packages | Strict-complete DDS | Remaining observations |
|---|---:|---:|---|
| `face.dds` | 29 | 18 | 11 incomplete streams |
| `face_normal.dds` | 29 | 0 | 22 incomplete streams, 7 zlib errors |
| `face_specular_roughness.dds` | 29 | 11 | 14 incomplete streams, 4 zlib errors |
| `eye_occlusion.dds` | 6 | 0 | 6 incomplete streams |
| `hair_col.dds` | 29 | 21 | 3 incomplete DDS streams, 2 zlib errors; 5 XML metadata segments |
| `hair_spe.dds` | 29 | 21 | 8 incomplete streams |
| `hair_parts_col.dds` | 26 | 1 | 24 incomplete streams, 1 zlib error |
| `hair_parts_spe.dds` | 26 | 1 | 25 incomplete streams |

“Incomplete” means the segment did not meet both strict zlib EOF and declared decoded-length checks. No dimensions or pixel formats are inferred for these streams.

## Automation added

Added:
- `tools/pes_model/dt_cpk_dds_payload_validation.py`
- `tools/pes_model/tests/test_dt_cpk_dds_payload_validation.py`

The validator checks WESYS segment boundaries, zlib EOF, declared decoded size, DDS magic/header fields, supported DXT block format, and exact mip-chain payload size. It reports non-DDS complete segments separately rather than treating XML metadata as a texture.

The Face CPK Extraction Probe workflow now runs four synthetic DDS regression tests and emits `dt-cpk-dds-payload-validation.json`.

The automated workflow completed successfully:
https://github.com/keeyx666/Native-Project/actions/runs/50559830288

CI report confirms:
- 203 DDS files with WESYS headers;
- 208 WESYS segments across those files;
- 78 strict-complete segments;
- 73 valid DXT DDS images with exact mip payload lengths;
- 5 complete XML materialset segments correctly classified as non-DDS;
- 116 incomplete streams and 14 zlib errors.

The 73 valid DDS images are 51 DXT1 and 22 DXT5. Their dimensions group as 29 at 512×512, 21 at 512×256, 21 at 256×128, one at 1024×256, and one at 512×128. The workflow also passed all four DDS-specific regression tests.

## Raw CPK provenance

The expanded source-byte audit in workflow run:
https://github.com/keeyx666/Native-Project/actions/runs/50560008024

confirms all 342 selected model, texture, and MTL entries match their raw nested CPK byte ranges exactly. This includes 29 entries each for `face.dds`, `face_normal.dds`, `face_specular_roughness.dds`, `eye_occlusion.dds`, `hair_col.dds`, and `hair_spe.dds`, plus 26 each for the two hair-parts textures. The leading 4 KiB/8 KiB bytes are present in the source entries; they are not introduced by extraction. Their semantics remain unresolved.

## Integrity and limitations

No DDS data is repaired, padded, cropped, or synthesized. No incomplete texture is treated as valid. Original CPK and extracted assets remain unchanged. Material references do not prove that every player-specific texture is selected by the runtime. No Body Global reference. No GLB exported.
