# PHASE232 — CPK TOC Flags for Face Textures and Shared Eyelash Search

## Scope
Read-only inspection of the CPK probe metadata already extracted from the release. No source archive was modified and no speculative texture transform was applied.

## CPK TOC findings
For the successfully parsed per-player face CPK entries, the TOC reports:
- `is_compressed = false`
- `request_compress = false`
- `file_size = extract_size`

This applies to sampled `face.dds`, `face_normal.dds`, and `eye_occlusion.dds` entries. Examples:
- Player 1080 (CPK probe index 4): normal map 299,405 bytes; eye occlusion 5,425 bytes.
- Player 1102 (index 5): normal map 300,776 bytes; eye occlusion 5,442 bytes.
- Player 1628 (index 16): normal map 301,715 bytes; eye occlusion 5,478 bytes.
- Player 881 (index 94): normal map 296,208 bytes; eye occlusion 5,520 bytes.

The TOC therefore does not describe these entries as CPK-compressed. The file bytes must be interpreted as the stored payload; a zlib failure is not explained by a CPK compression flag.

## Shared eyelash search
The successfully parsed CPK TOC metadata inspected in the available probe manifest contains no path named `face_eyelash.dds`. The extracted per-player face tree also contains no such file. The material reference remains unresolved and likely belongs to a different common-asset archive or release package not represented by the current 29-player extraction subset.

## Evidence boundary / correction
This phase does not identify the internal format of `face_normal.dds` or `eye_occlusion.dds`. It only establishes that the relevant CPK TOC entries are stored uncompressed according to their metadata and that the common eyelash path was not present in the inspected TOC subset.

The previous observations about individual file prefixes remain separate raw-byte observations; do not infer a decoder or encryption from them.

## Next gate
Recover or inspect the original common-face CPK/archive containing `model/character/face/common/`. For unresolved textures, compare raw stored bytes and file sizes with known-good face texture payloads, then identify a documented PES/X360 texture container format before implementing any parser.
