# PHASE278 — Embedded WESYS Markers in Face Texture Files: Correction to Byte-Zero Inventories

## Purpose

Clarify the scope of earlier texture inventories that searched only for a WESYS signature at byte zero. The newer PHASE273/275/277 scanners search the entire file for aligned WESYS headers and validate each segment independently.

This phase does not replace the earlier raw-byte observations. It expands them from byte-zero checks to whole-file boundary detection.

## face_normal.dds

The 29 per-player `face_normal.dds` files contain an aligned WESYS header somewhere in the file:

| Header offset | Files |
|---:|---:|
| 0 | 2 |
| 4096 | 20 |
| 8192 | 7 |
| **Total** | **29** |

The two offset-zero files correspond to the previously observed player-specific WESYS variants. The other 27 do not begin with WESYS at byte zero, but they do contain an aligned WESYS header later in the file.

None of the 29 normal-map segments currently passes strict zlib EOF plus exact declared decoded-size validation. Their internal DDS headers and dimensions therefore remain unverified.

## eye_occlusion.dds

Across 29 per-player files:
- 6 contain an aligned WESYS header at offset 4096;
- 23 contain no aligned WESYS header anywhere in the extracted file;
- none of the 29 begins with ordinary DDS magic at byte zero;
- none of the six embedded WESYS segments passes strict zlib EOF and exact decoded-size validation.

The remaining 23 files remain format-unidentified. No encryption or corruption claim is made.

## Relation to earlier phases

- PHASE230 and PHASE233 correctly recorded byte-zero observations for their samples.
- PHASE231's broad statement that no normal map began with WESYS was corrected by PHASE233 for the two offset-zero examples.
- The current whole-file scan adds another layer: 27 more normal maps have embedded WESYS headers at offsets 4096 or 8192, even though those files do not begin with the signature.
- The existing `tools/pes_model/pes2018_wesys_asset_decoder.py` checks only `raw[3:8]` and assumes the wrapper begins at byte zero. It is therefore not a suitable general decoder for these embedded-header variants. The newer audit tools deliberately inventory and validate segments without changing that older decoder.

## Provenance and boundaries

PHASE276 confirms that all 342 selected model, DDS, and MTL entries match raw nested CPK bytes exactly. Thus the embedded markers and opaque leading regions are present in the stored source entries, not introduced by extraction.

The full-file scanner has not assigned semantics to leading regions or to the six eye-occlusion wrappers. A marker occurrence is not sufficient to declare the following bytes a valid texture stream.

## Next gate

Investigate the exact byte structure of the leading regions and the six embedded eye-occlusion segments using only repeatable, source-grounded boundaries. Do not strip prefixes, join unrelated segments, or infer a common decoder from file extensions. For all 29 normal maps and 29 eye-occlusion files, keep DDS readiness blocked until a complete, exact payload and valid DDS header are demonstrated.

## Integrity

Read-only analysis. Original assets unchanged. No speculative transforms or decoder. No Body Global reference. No GLB exported.
