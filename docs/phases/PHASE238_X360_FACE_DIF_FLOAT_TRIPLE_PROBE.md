# PHASE238 — FACE DIF Repeating Record Float-Triple Probe

## Scope
A read-only numeric interpretation probe was run against all 29 decoded 960-byte FACE DIF payloads already extracted from the per-player XML files. This phase interprets candidate 12-byte regions as three big-endian float32 values for statistical testing only. No fields are assigned production names and no runtime changes were made.

## Repeating layout observation
The 33 repeated 16-byte blocks begin at offsets 240, 256, 272, ... 752:
- bytes +0..+11 vary by player.
- bytes +12..+15 are constant across all 29 players at each corresponding block position.
- Interpreting bytes +0..+11 as three big-endian float32 values yields finite values for all 29 players in every block.
- The candidate values are small (roughly within ±0.018 in the sampled components), rather than looking like large integer offsets or obvious pointer values.

This makes a 3×float32 payload per 16-byte record a plausible structural interpretation. It does not prove that these are position deltas or morph vectors.

## Header-region numeric observations
At offsets 44, 48, and 52, big-endian float interpretations are finite across all 29 players and vary by player. At offset 40, the value is effectively zero across the sample. The header region at offsets 40–71 therefore contains additional structured numeric data, but its layout and meaning are not established.

The three equal float values at offsets 8, 12, and 16 remain player-dependent (range approximately 0.90–1.11674); their semantics remain unknown.

## Interpretation boundary
A 12-byte region that decodes as three finite floats is not, by itself, proof of a 3D morph delta. The repeated 4-byte constant tails may be flags, indices, padding, or another field; their semantics are unknown. No facial blendshape names, target topology, or per-vertex mapping have been identified.

## Next validation
1. Compare the 33 candidate float triples against per-player face geometry deltas for matched vertex topology, if such independent geometry pairs can be established.
2. Inspect the 4-byte tail values as unsigned/signed integers and floats across all records.
3. Check whether the 33 records form stable semantic groups across players.
4. Keep the payload opaque in production until at least one independent geometric correlation validates the interpretation.

## Gate status
- Candidate 33 × (12-byte float triple + 4-byte constant tail): STRUCTURALLY PLAUSIBLE.
- Morph-target interpretation: NOT PROVEN.
- Vertex correspondence: NOT ESTABLISHED.
- Facial animation semantics: NOT ESTABLISHED.
- Skeleton hierarchy / bind pose: NOT ESTABLISHED.
