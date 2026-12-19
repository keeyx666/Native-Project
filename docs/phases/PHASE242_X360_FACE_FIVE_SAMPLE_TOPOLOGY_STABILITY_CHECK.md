# PHASE242 — Five-Sample X360 Face Topology Stability Check

## Scope
A read-only topology comparison was run across five successfully decoded X360 face models:
- Player IDs 3214 and 881 from the per-player face extraction.
- Historical sample IDs 100117, 100140, and 100148.

The comparison covers the four mesh slots in model order: face, eyelash, eye occlusion, and head. For each pair, it checks exact index-buffer equality and the overlap of unordered triangle vertex-index triples. This is an index-space comparison only; it does not establish anatomical correspondence.

## Mesh counts
The five samples have the same four mesh slots and triangle counts:
- Face: 2,690 triangles each; vertex counts range from 1,374 to 1,388.
- Eyelash: 104 triangles and 134 vertices each.
- Eye occlusion: 46 triangles and 40 vertices each.
- Head: 1,158 triangles each; vertex counts range from 630 to 636.

The face and head vertex counts vary in some samples, so direct same-index comparison is not generally safe.

## Topology comparison
No pair has an identical complete index buffer in any of the four mesh slots.

The highest unordered-triangle overlap observed per mesh was:
- Face: 1,518 of 2,690 triangles shared (3214 vs 100117).
- Eyelash: 72 of 104 shared (100148 vs 100117).
- Eye occlusion: 32 of 46 shared (100140 vs 100148).
- Head: 928 of 1,158 shared (881 vs 100148).

Even the strongest head comparison is not identical; 230 of 1,158 triangles are not shared in that pair. Unordered-triangle overlap ignores triangle order and winding, so it is a permissive similarity measure, not a proof of equivalent topology.

## Interpretation
The additional three historical samples do not reveal a mesh slot with stable, identical indexed topology across all five models. The head and small auxiliary meshes show partial structural reuse, but their complete index buffers differ between every tested pair.

This does not prove that there is no shared canonical topology after remapping or geometric registration. No remapping has been established in this phase.

The 33-record FACE DIF table therefore still cannot be correlated to cross-player vertex deltas by assuming stable vertex indices. The 33-record count matching the face bone-palette size remains an unproven coincidence/candidate relationship.

## Gate status
- Five successfully decoded samples compared: CONFIRMED.
- Same mesh slots and triangle counts: CONFIRMED for these five samples.
- Identical full index buffer across any pair: NOT FOUND.
- Stable cross-player vertex-index correspondence: NOT ESTABLISHED.
- Canonical remapping / anatomical correspondence: NOT TESTED.
- DIF-to-geometry semantic mapping: BLOCKED / NOT PROVEN.
- Production decoder use of DIF: NOT AUTHORIZED.

## Next validation
1. If further work is justified, investigate whether topology can be aligned through a defensible remapping based on geometry and UVs, validated on multiple independent pairs.
2. Prefer an independent format consumer or documented DIF schema over speculative field naming.
3. Keep the DIF payload opaque in production until semantic meaning and correspondence are independently demonstrated.
