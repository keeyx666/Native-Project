# PHASE221 — Direct X360 Face/Hair Sample Wrapper Comparison

## Source recovery

Recovered the exact historical three-player sample set from GitHub Actions artifact `pes18-cpk-map-dt36_x36.cpk` (artifact ID `17178191309`, run `50187706439`). The artifact contains raw extracted model binaries under `sample-face-assets/`, plus the corresponding CPK TOC and sample inspection report.

The six model files are three face models and three hair models:
- players: `100117`, `100140`, `100148`
- model types: `face_high_x360.model`, `hair_high_x360.model`

This resolves the earlier missing-source limitation: the historical skinning audit's six model files are now available as raw binaries.

## SHA-256 inventory

| Player | Model | File bytes | SHA-256 |
|---|---|---:|---|
| 100117 | face_high_x360.model | 131446 | `c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29` |
| 100117 | hair_high_x360.model | 84431 | `9e090d732712a67c59295e2959afc7df0ae926de9a241708a9669f680aa678c4` |
| 100140 | face_high_x360.model | 128403 | `3fb481008ac912953c5edb2f85c2a356625cee4ea8d5447c4edd22cbb3c93115` |
| 100140 | hair_high_x360.model | 19820 | `c6b4aef67ba2307363def89c79c0c8da4a74e8f95424573697f9d07e9d39e139` |
| 100148 | face_high_x360.model | 131665 | `5d610506e685f8add3a982820fe67064d4e6c989f4893c0da4d60cca6d232161` |
| 100148 | hair_high_x360.model | 66932 | `3a16e1594335a7ea2da8ecff456a42fb03ff7c3f540f6c086f5bf4d1b02d0241` |

## Confirmed outer wrapper

All six recovered files share the same 16-byte WESYS-style wrapper:
- bytes 0–7: `01 10 01 57 45 53 59 53`
- bytes 8–11: big-endian compressed payload length
- bytes 12–15: big-endian declared decompressed length
- zlib stream begins at byte offset 16

For all six files:
- declared compressed length equals actual file length minus 16;
- zlib decompression reaches EOF;
- decompressed length equals the declared length;
- decompressed payload begins with `MODEL\0\0\0`;
- the same big-endian inner-header probe is present: relative section-array offset 16, version 19, unknown field 536870912, flags 0, section-array header values 12, 11, 4.

This is direct binary evidence that the six historical face/hair samples and the WESYS-style subset in the 29-player face batch share the same outer wrapper family and inner MODEL header signature.

## Comparison to the 29-player batch

The earlier 29-player validation found four WESYS-style face files and 25 files with other/unrecognised prefixes. The six recovered samples now provide known-good examples of the WESYS wrapper, including hair models. The 25 other-prefix files must remain a separate format investigation; this comparison does not establish that they are encrypted or corrupt.

The earlier parser errors for newer face IDs 3214 and 881 remain unresolved despite successful zlib decompression. The incomplete zlib streams reported for IDs 1080 and 2137 also remain unresolved. Matching the wrapper does not itself prove the inner record parser is correct.

## Skinning audit linkage

The existing CSV identifies three player sample IDs (100117, 100140, 100148), each with face and hair geometry rows. Thus “six models” means the six raw face/hair model files across three players, not six separate player IDs.

The existing structural skinning findings remain scoped to those six files: 20 meshes, 10,157 vertices, 16 explicit weighted meshes and four indices-only meshes. This phase adds raw-file provenance and wrapper validation; it does not change those mesh counts or certify a complete GLB export.

## Next technical gates

1. Run the existing parser against all six recovered raw binaries in a reproducible batch and capture per-file section/record boundaries.
2. Compare those successful records against IDs 3214 and 881 to localise the exact record boundary mismatch.
3. Inspect 1080 and 2137 stream truncation against original CPK entry boundaries and source archive hashes.
4. Keep the 25 other-prefix files out of the WESYS decoder until an authoritative container format or validated transform is identified.
5. Continue mesh/material/texture/skeleton conversion only after parser and source-to-output validation pass.

## Scope and safety

- Diagnostic/documentation only.
- No production decoder changed.
- No Android UI, APK, player registry, or `.Xsave` changed.
- No model is promoted to a finished player or GLB by this wrapper comparison.
