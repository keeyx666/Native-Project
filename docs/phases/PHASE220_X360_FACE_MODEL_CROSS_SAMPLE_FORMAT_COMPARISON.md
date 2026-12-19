# PHASE220 — X360 FACE MODEL CROSS-SAMPLE FORMAT COMPARISON

Date: 2026-12-19  
Branch: main  
Scope: compare the 29 real-player face model validation records against the six-model skinning audit already committed in `assets/pes18-x360-model-audit/`. This is a read-only evidence report; no decoder or Android integration is introduced.

## Inputs

- 29 extracted real-player face models recorded by the Face Model Format Validation workflow artifact.
- Existing six-model skinning audit: `assets/pes18-x360-model-audit/mesh_skinning_validation.csv` and `summary.json`.
- Existing transform comparison: `assets/pes18-x360-model-audit/transform-matrix-validation.md`.

## Results from the 29 real-player face files

- 29 files were found in extracted player folders.
- 4 files have a WESYS-style 16-byte prefix; 25 have unrecognised prefixes.
- All four WESYS-style files have declared compressed sizes equal to the actual payload sizes.
- All four decoded payloads begin with `MODEL\0\0\0`, and both endian probes produce the same header-level values: section-array relative offset 16, format version 19, and section-array header values [12, 11, 4] under big-endian interpretation.
- Files 3214 and 881 decompress to the declared 188,848 bytes and reach the reference parser, which fails with `InvalidModel('Unexpected end of record')`.
- Files 1080 and 2137 declare uncompressed sizes of 199,872 and 223,264 bytes, but the available zlib streams terminate early at 197,105 and 221,002 bytes respectively (`zlib_eof=false`). They cannot be treated as complete model payloads.
- The 25 unrecognised-prefix files have distinct first-eight-byte values in this sample. The current workflow intentionally does not try arbitrary decompression or decryption against them.

## Comparison with the six-model skinning audit

The committed six-model audit covers 6 face/hair model files, 20 meshes, and 10,157 vertices. It reports valid explicit weight sums and in-range bone indices for the inspected data.

That audit is a mesh/skinning-structure result. It does not provide raw binary headers for those six sample files in the repository, so a byte-for-byte container-header comparison with the 29 new files cannot be claimed from the committed CSV/summary alone. Likewise, the 29-file report has not yet parsed mesh records successfully, so mesh-level parity between the two sets is not established.

The existing transform audit compares 130 bone-matrix pairs. Only 36/130 are below 1e-4 maximum absolute error after inversion; therefore transform-space equivalence is not universally proven.

## Interpretation

1. The four WESYS-style files share a consistent outer header and model-header interpretation, but the reference parser does not fully parse any of them.
2. The two complete zlib streams failing at the reference parser indicate a model-record/layout compatibility issue, not proof that the files are corrupt.
3. The two incomplete streams require source-boundary/decompression investigation before parsing.
4. The 25 unrecognised prefixes remain an unresolved container variant. Their prefixes alone do not prove encryption.
5. The older six-model mesh audit is useful structural evidence, but it cannot currently serve as a raw-container decoder oracle for these 29 files.

## Next evidence gates

- Recover raw bytes for the six previously audited sample files, with exact paths and SHA-256 hashes, to permit a true outer-container comparison.
- Determine the WESYS payload boundary and expected decompressed lengths for IDs 1080 and 2137 without modifying source bytes.
- Trace the exact record boundary that causes the reference parser to report `Unexpected end of record` for IDs 3214 and 881; add a bounded diagnostic parser only after field widths and offsets are supported by evidence.
- Identify the 25-file container variant from authoritative format/runtime evidence. Do not brute-force transforms or guess a key/decoder.
- Only after mesh/vertex/index/material parsing passes should the pipeline attempt a GLB export and bind-pose comparison.

## Decision

**PASS:** 29 extracted file inventory; four WESYS outer-header/size checks; two complete decompressions; prior six-model mesh/skinning checks remain valid within their stated sample scope.

**BLOCKED:** 29-file model parsing, 25-file container identification, complete decompression for IDs 1080/2137, cross-sample raw-header comparison, GLB conversion, and Android integration.

No source archive, extracted model, player registry, Android UI, APK, or `.Xsave` data was modified.
