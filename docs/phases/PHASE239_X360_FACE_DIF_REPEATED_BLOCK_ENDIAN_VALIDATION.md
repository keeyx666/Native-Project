# PHASE239 — FACE DIF Repeated Block Tail and Endian Validation

## Scope
A read-only validation was run over the 29 decoded 960-byte FACE DIF payloads. It focused on the 33 repeated 16-byte blocks beginning at offsets 240, 256, ... 752.

## Confirmed byte layout
Across all 29 payloads and all 33 records (957 records total):
- Bytes +0..+11 decode as three finite big-endian float32 values.
- Bytes +12..+15 are exactly `00 00 00 00` in every record.
- Little-endian float interpretation is not plausible: it produces extreme magnitudes (up to approximately 10^38) and many non-finite values.
- The 957 big-endian triples have small magnitudes: overall component range approximately -0.022842 to +0.019937; no component has absolute value greater than 1.
- The vectors are player-dependent. Across each of the 33 record positions, between 28 and 29 distinct vectors occur among the 29 players.
- All 29 complete 33-record vector sequences are distinct.

## Structural implication (not semantic proof)
The repeated record layout is now strongly established as:
`float32_be x, float32_be y, float32_be z, uint32_be zero`
for 33 records per player.

The record count of 33 matches the size of the face mesh's bone palette observed in the X360 model audit. This is a potentially meaningful correspondence, but it is only a count match. There is not yet evidence that each DIF vector maps one-to-one to a bone, nor that the vectors are morph offsets, bone translations, or animation data.

## Gate status
- 33 × 16-byte repeated record layout: CONFIRMED.
- Three big-endian float32 values per record: STRONGLY SUPPORTED.
- Four-byte zero tail: CONFIRMED.
- One-to-one mapping to 33 face palette bones: UNPROVEN.
- Morph-target / facial-animation meaning: UNPROVEN.
- Production decoder use: NOT AUTHORIZED.

## Next validation
1. Compare the 33 records with the 33-entry face palette order and global bone IDs across multiple models.
2. Inspect whether the vector triples correlate with known face-model bone matrices or geometry in a consistent coordinate space.
3. Seek an independent DIF consumer/format definition before assigning semantics.
4. Keep the production pipeline treating DIF as opaque until semantic validation succeeds.
