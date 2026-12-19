# PHASE233 — Corrected Face Texture Header Inventory and Common Eyelash Search

## Scope
Rechecked the actual extracted files and the 111-entry CPK probe ZIP at byte level. This phase supersedes the over-broad header statement in PHASE231. No production code or source assets were changed.

## Corrected face_normal.dds inventory
There are 29 extracted `face_normal.dds` files:
- Exactly 2 begin with the recognized 16-byte WESYS wrapper signature: player IDs 3214 and 881.
- The remaining 27 do not begin with that signature.
- None begins with ordinary DDS magic at byte zero.
- The 29 files have 28 distinct first-eight-byte prefixes (3214 and 881 share the WESYS signature).

Observed examples:
- 3214: 282,915 bytes; prefix `0110015745535953`; declared compressed length 282,899; declared output length 349,680.
- 881: 296,208 bytes; same WESYS prefix; declared compressed length 296,192; declared output length 349,680.
- 1080: 299,405 bytes; does not begin with the WESYS signature.

This explicitly corrects PHASE231's statement that none of the 29 normal maps had the WESYS signature. PHASE230's player-specific WESYS observations for 3214/881 are confirmed by the raw extracted files.

## Corrected eye_occlusion.dds inventory
There are 29 extracted `eye_occlusion.dds` files:
- 0 begin with the recognized WESYS wrapper.
- 0 begin with ordinary DDS magic at byte zero.
- All 29 have distinct first-eight-byte prefixes.

No internal format is established by this observation.

## Common eyelash search boundary
A filename/path search of the 111-entry CPK probe ZIP and the extracted face tree found no `face_eyelash.dds` and no path containing `face/common`. This means the shared texture is not present in the inspected probe artifact/subset. It does not establish absence from the complete release or from other CPK archives not included in this artifact.

## CPK metadata boundary
Previously inspected TOC entries for the per-player texture files report no CPK compression and matching stored/extracted sizes. This does not explain their internal payload formats. The wrapper/container interpretation must be handled at the file payload layer.

## Next gate
Obtain the complete source release/common-asset CPK set or its TOC listing, then search the exact shared path `model/character/face/common/face_eyelash.dds`. For normal maps, investigate the two confirmed WESYS-wrapped files separately from the other 27 variants; for eye occlusion, keep format unidentified. Do not infer encryption or apply speculative transforms.
