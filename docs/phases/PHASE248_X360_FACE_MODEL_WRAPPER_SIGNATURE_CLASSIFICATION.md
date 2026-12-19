# PHASE248 — X360 Face Model Wrapper Signature Classification

## Scope
A read-only header survey was run over all 29 per-player `face_high_x360.model` files in the run-6 extraction artifact. Only the first 32 bytes and file lengths were inspected for this phase; no decompression or mutation was attempted.

## Observed signature distribution
- Total face-high model files: 29.
- Files beginning with the known 16-byte WESYS wrapper marker `01 10 01 57 45 53 59 53`: 4.
- The four WESYS candidates are player IDs 1080, 2137, 3214, and 881.
- Of those four, 3214 and 881 pass the current strict zlib EOF and declared-size checks; 1080 and 2137 do not reach zlib EOF.
- The remaining 25 files have distinct first-eight-byte prefixes and do not match the currently recognised WESYS marker.
- File lengths vary across the 29 models (approximately 129 KB to 155 KB); no common fixed-size record is established from length alone.

## Interpretation boundary
The 25 distinct prefixes are classified as unrecognised by the current decoder only. This does not establish encryption, corruption, compression type, or a specific alternate wrapper. A high-entropy-looking prefix is not sufficient evidence for any of those claims.

The two incomplete WESYS streams are likewise not labelled corrupt: truncation, alternate framing, or a different stream boundary remain unresolved possibilities.

## Next validation
1. Compare the first 64–256 bytes of all 29 models against known PES/X360 wrapper families and any documented archive-level framing.
2. Check CPK TOC metadata for each corresponding file where available, while keeping file-level and archive-level compression distinct.
3. Test alternate decoders only when their signatures and framing rules are supported by independent evidence.
4. Preserve all original bytes and do not attempt speculative decrypt/decompress transforms.

## Gate status
- 29 face-high model headers surveyed: CONFIRMED.
- Four known WESYS markers: CONFIRMED.
- Two strict WESYS model decodes pass: CONFIRMED.
- 25 non-WESYS prefixes are distinct in this sample: CONFIRMED.
- Alternate wrapper format identified: NO.
- Encryption or corruption established: NO.
- Additional geometry pairs validated: NO.
