# PHASE283 — WESYS Opaque Leading-Region Byte Characterization

## Scope

Characterize leading byte regions before the first aligned WESYS header without attempting to decode, decrypt, strip, concatenate, or otherwise transform them. This is a statistical and exact-byte inventory only.

Source artifact:
- Face CPK Extraction Probe: https://github.com/keeyx666/Native-Project/actions/runs/50560866033
- Artifact: `keeyx-face-cpk-probe`, ID `17339381151`
- 374 files with aligned WESYS headers in the retained 29-player sample.

## Direct analysis

Across 374 WESYS files, 160 have a non-empty region before the first aligned WESYS header:

| Leading region length | Files |
|---:|---:|
| 2048 bytes | 5 |
| 4096 bytes | 142 |
| 8192 bytes | 13 |
| **Total** | **160** |

Byte-level characteristics of these 160 regions:
- Shannon entropy range: 7.854206–7.962893 bits per byte.
- Mean Shannon entropy: 7.926920 bits per byte.
- Distinct byte values: 255 or 256 per region.
- Mean zero-byte ratio: 0.339966%.
- Mean printable-ASCII ratio: 35.700150%.
- No tested common file signature (MZ, ZIP, ELF, DDS, MODEL, WESYS, PNG, JPEG, GZIP) appears at the beginning of any leading region.
- 157 unique (length, SHA-256) pairs occur among 160 regions.

Three exact duplicate groups remain, each containing two `hair_d_x360.model` leading regions of 4096 bytes:
- players `63614` and `928`;
- players `866` and `892`;
- players `920` and `934`.

For players with both a non-empty `face_high_x360.model` and `hair_d_x360.model` leading region, no exact same-length prefix hash matches across those two model families.

## Interpretation limits

These measurements show that the leading regions are byte-dense, high-entropy data with few zero bytes and no tested common signature at byte zero. They do **not** establish encryption, compression, obfuscation, or any specific file/container format. High entropy alone cannot distinguish those possibilities.

No attempt was made to scan arbitrary offsets for guessed magic values or to brute-force transforms. The existing exact-byte provenance remains the basis for asserting these regions are present in the source CPK entries.

## Automation added

Added:
- `tools/pes_model/dt_cpk_wesys_opaque_region_characterization.py`
- `tools/pes_model/tests/test_dt_cpk_wesys_opaque_region_characterization.py`

The Face CPK Extraction Probe workflow now emits `dt-cpk-wesys-opaque-region-characterization.json` and tests entropy calculation, leading-region statistics, and offset-zero handling.

The characterization completed successfully in:
https://github.com/keeyx666/Native-Project/actions/runs/50561261699

The generated `dt-cpk-wesys-opaque-region-characterization.json` confirms all 160 prefix counts, entropy statistics, 157 unique hashes, and the three duplicate groups listed above. The new characterization regression tests passed. The full Face CPK workflow also completed successfully, including all previously established model, DDS, provenance, and readiness checks.

## Integrity

Read-only statistics and hashing. Original CPK and extracted assets unchanged. No decoding, decryption, prefix stripping, concatenation, padding, or synthesized data. No Body Global reference. No GLB exported.
