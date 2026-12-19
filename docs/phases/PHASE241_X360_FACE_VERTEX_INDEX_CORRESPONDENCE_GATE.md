# PHASE241 — Cross-Player Face Vertex Index Correspondence Gate

## Scope
A read-only comparison was run between X360 face models for players 3214 and 881. The decoded geometry streams were compared mesh-by-mesh: vertex counts, position streams, UV streams, skin indices/weights, and triangle index topology. No production decoder changes were made.

## Observations

Both models expose the same four mesh vertex counts:
- Face: 1,374 vertices.
- Eyelash: 134 vertices.
- Eye occlusion: 40 vertices.
- Head: 630 vertices.

The corresponding position streams have similar overall spatial patterns, with high per-axis correlations in several meshes. However, none of the four position streams is byte-for-byte identical. UV streams, skin index streams, and skin weight streams also differ.

The triangle index buffers are not identical. Comparing triangle sets while ignoring triangle order and winding also fails to establish identical topology:
- Face: 884 of 2,690 triangles are shared as unordered vertex triples.
- Eyelash: 57 of 104 shared.
- Eye occlusion: 27 of 46 shared.
- Head: 825 of 1,158 shared.

The head mesh has the strongest positional and UV similarity, but its complete triangle topology still differs. Similar counts and spatial correlation do not establish stable vertex correspondence.

## Interpretation

The matching vertex counts across players are insufficient to claim that vertex index N represents the same anatomical point in both models. The triangle topology differences show that the two samples cannot be treated as a proven identical indexed mesh.

Therefore, direct per-index geometry-delta comparison between players 3214 and 881 is not a valid independent test for assigning semantics to the 33 DIF vectors.

This result does not prove that all 29 player models have unrelated topology. It only establishes that the two tested models do not pass the strict same-index/same-topology correspondence gate.

## Gate status
- Same four mesh vertex counts: CONFIRMED.
- Identical per-index positions: NOT CONFIRMED.
- Identical UV streams: NOT CONFIRMED.
- Identical skin streams: NOT CONFIRMED.
- Identical triangle topology: NOT CONFIRMED.
- Cross-player vertex-index correspondence: NOT ESTABLISHED.
- DIF-to-geometry semantic mapping: BLOCKED / NOT PROVEN.

## Next validation
1. Compare topology and vertex streams across additional players to determine whether any mesh family has a stable subset or canonical topology.
2. If a stable correspondence can be found, validate it with multiple independent player pairs.
3. Otherwise, investigate DIF structure through an independent format consumer or controlled in-game asset variation; do not infer morph semantics from vertex-count coincidence.
