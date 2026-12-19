# PHASE236 — Cross-Player FACE DIF Payload Comparison

## Scope
Compared the embedded `<dif>` payloads from all 29 extracted per-player `face.xml` files. Each XML was first decoded from its 16-byte WESYS wrapper, then the base64 DIF block was decoded. No external archive or speculative transform was needed.

## Cross-player results
- 29 of 29 XML files yielded a DIF payload.
- Every decoded DIF payload is exactly 960 bytes.
- All 29 begin with ASCII `FACE`.
- All 29 have big-endian version value 5 at byte offset 4.
- All 29 payload SHA-256 hashes are distinct.
- The three big-endian float32 values at offsets 8, 12, and 16 are equal within each payload, and vary across player IDs. Across the sample, this scalar ranges from approximately 0.90 to 1.00.
- Other fields later in the payload also vary between players; the payloads are not identical templates.

## What this supports
The DIF payload is a consistent version-5, 960-byte per-player data structure with player-dependent values. The repeated equal scalar at offsets 8, 12, and 16 is a stable structural observation and may represent a replicated parameter, but its meaning is not established.

## What this does not support
The comparison does not identify the record layout or semantics of the remaining 940 bytes. It does not establish morph targets, facial animation data, skeleton hierarchy, bind pose, or inverse-bind matrices. No field should be named or consumed by production code based only on this comparison.

## Bind-pose gate status
- Payload size/magic/version consistency: PASS (29/29).
- Player-dependent payload variation: CONFIRMED.
- DIF field schema and semantics: UNKNOWN.
- Parent-child hierarchy: NOT ESTABLISHED.
- Matrix semantic: NOT ESTABLISHED.
- Skinned bind-pose reconstruction: NOT VALIDATED.

## Next gate
Create a byte-offset diff map across all 29 payloads and classify constant versus variable ranges. Then correlate only independently verified fields against known per-player model/texture metadata. Keep the binary opaque until a stable schema is supported by multiple independent checks.
