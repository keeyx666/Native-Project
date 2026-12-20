# PHASE276 — FACE Texture Source-Byte Provenance and Incomplete Segment Boundary

## Scope

Confirm whether the leading opaque bytes and incomplete WESYS streams in player texture files are present in the original nested CPK entries or introduced by extraction. The comparison is byte-for-byte and uses each nested CPK TOC entry's `file_offset`, `file_size`, and extracted file path.

## CI result

The expanded source-byte audit completed successfully in:
https://github.com/keeyx666/Native-Project/actions/runs/50560008024

Artifact:
- `keeyx-face-cpk-probe`
- ID `17338154740`
- Report: `dt-cpk-face-asset-entry-byte-audit.json`

All **342/342** selected entries match the original raw nested CPK bytes exactly. For every entry:
- the CPK entry is marked uncompressed;
- the stored size matches the extracted file size;
- the byte range beginning at `file_offset` from the start of the nested CPK has the same SHA-256 and bytes as the extracted file;
- the alternative `ContentOffset + file_offset` range does not match.

## Per-asset provenance

| Asset | Entries | Exact byte matches |
|---|---:|---:|
| `face_high_x360.model` | 29 | 29 |
| `hair_d_x360.model` | 29 | 29 |
| `hair_high_x360.model` | 29 | 29 |
| `face.dds` | 29 | 29 |
| `face_normal.dds` | 29 | 29 |
| `face_specular_roughness.dds` | 29 | 29 |
| `eye_occlusion.dds` | 29 | 29 |
| `hair_col.dds` | 29 | 29 |
| `hair_spe.dds` | 29 | 29 |
| `hair_parts_col.dds` | 26 | 26 |
| `hair_parts_spe.dds` | 26 | 26 |
| `face.mtl` | 29 | 29 |
| **Total** | **342** | **342** |

## Interpretation

The leading 4096/8192-byte regions and all observed incomplete DDS streams are intrinsic to the stored nested CPK entries, not artifacts of the extraction operation or an incorrect `ContentOffset` adjustment.

This establishes byte provenance only. It does not explain what the leading bytes represent, whether they are metadata, another payload segment, or part of a larger container-level framing convention. No decoder or semantic label is inferred.

For many files with a WESYS header at offset 4096 or 8192, the header's declared compressed-size field equals whole-file length minus 16, while the bytes available after the header are shorter by exactly the header offset. The strict zlib decoder consequently reports an incomplete stream or an error. This arithmetic pattern is recorded as evidence, not treated as permission to prepend, strip, or reconstruct bytes.

## Combined DDS status

The automated DDS report from the same workflow confirms 203 DDS files with WESYS headers and 208 segments:
- 73 segments are valid DXT DDS images with exact mip payload lengths;
- 5 strict-complete segments are XML materialset data, not DDS images;
- 116 streams are incomplete;
- 14 streams return zlib errors.

The 73 valid images consist of 51 DXT1 and 22 DXT5 files. No incomplete texture was accepted as valid.

## Next investigation gates

1. Compare the leading opaque regions across same-player assets and asset families without assuming they are padding.
2. Determine whether the wrapper framing can be described from exact boundaries and consistent metadata alone.
3. Revisit the 27 incomplete face MODEL streams only after a supported framing rule is demonstrated.
4. Continue validating per-player texture references and exact material bindings.

## Integrity

All checks are read-only. Original CPK, MODEL, DDS, and MTL assets remain unchanged. No prefix stripping, padding, synthesis, brute-force transformation, or guessed decoder. No Body Global reference. No GLB exported.
