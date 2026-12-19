# PHASE253 — Five-Player Hair-High Mesh Decode and Attribute Comparison

## Scope
Read-only geometry decoding of the five compact hair-high X360 models (1080, 2137, 3214, 881, 922) extracted in Face CPK Extraction Probe run #6. The existing local big-endian diagnostic parser was used to decode geometry records, vertex descriptors, face-index streams, bone names, bone groups, materials, positions, UVs, bone-index bytes, and weight vectors. No source asset or production decoder was modified.

## Decode coverage
All five files independently pass the WESYS wrapper checks and the current MODEL root-array preflight. The geometry parser successfully decoded both geometry records and both mesh definitions for all five players.

Per player:
- 2 geometry records / 2 mesh definitions.
- Hair mesh: 427 vertices, 700 triangles, material `hairTubeShader`, bone palette size 11.
- Head mesh: 341 vertices, 572 triangles, material `head_phong`, bone palette size 4.
- Total: 768 vertices and 1,272 triangles.
- 11 named bones, with identical ordered names across the five files:
  `sk_neck`, `sk_head`, `dsk_neckback`, `dsk_scm`, `skf_jaw`, `skf_brow_o_l`, `skf_brow_i_l`, `skf_brow_i_r`, `skf_brow_o_r`, `skf_cheek_s_l`, `skf_cheek_s_r`.
- Bone-group sizes: 11 and 4.
- Each mesh exposes position, normal, tangent/secondary vector, UV, packed bone-index, and weight attributes under the current field mapping.

## Cross-player attribute comparison
Player 1080 is used as the byte-decoded attribute baseline. The other four players have the same vertex and index counts, but are not interchangeable copies.

| Player | Hair positions changed | Hair UV scalar values changed | Hair indices changed | Head positions changed | Head UV scalar values changed | Head indices changed |
|---|---:|---:|---:|---:|---:|---:|
| 1080 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2137 | 1,281 | 10 | 2,090 | 965 | 609 | 1,709 |
| 3214 | 1,246 | 10 | 2,093 | 989 | 8 | 1,705 |
| 881 | 1,259 | 12 | 2,087 | 999 | 0 | 1,705 |
| 922 | 1,281 | 20 | 2,100 | 1,023 | 606 | 1,694 |

Counts for positions and UVs are scalar component counts, not vertex counts. Index differences count individual index values, not triangles.

## Skinning comparison
- Bone names and ordered bone-group sizes match across all five.
- Hair-mesh packed bone-index values differ slightly for players 2137, 3214, 881, and 922 versus 1080.
- Head-mesh packed bone-index values match 1080 for all five.
- Head-mesh weights match exactly for 3214 and 881; for 2137 and 922, small numerical differences occur (maximum absolute difference approximately 7.01e-6).
- Hair-mesh weight differences are present in all four comparisons; the largest observed component difference is approximately 0.97399 for player 922. This is a real difference in decoded data and must not be normalized away without understanding the influence mapping.
- This phase does not claim final skin deformation correctness. Palette-local index to global bone mapping and bind/inverse-bind matrix semantics remain separate validation gates.

## Interpretation boundary
- The compact five-file subtype is now confirmed to contain two parseable mesh records with consistent topology counts and named rig layout.
- Geometry and index streams vary by player. A single shared mesh cannot replace the player-specific geometry.
- Matching bone names do not prove identical matrix semantics or deformation behavior.
- Texture/material shader interpretation and the shared eyelash dependency are not fully resolved here.
- No GLB export, runtime integration, or production decoder change is authorized by this diagnostic result alone.

## Next validation
1. Resolve each mesh's local bone-index values through its declared bone palette and validate every active influence against the global 11-bone list.
2. Check per-vertex weight sums, finite values, nonnegative values, and active-lane counts for all five models.
3. Validate triangle winding, degenerate triangles, and geometric bounds.
4. Validate decoded positions/normals/UVs against rendered diagnostic previews and known texture/material assignments.
5. Only after these checks, produce a separate diagnostic GLB for visual inspection; do not merge it into the app runtime yet.

## Gate status
- Five models decoded into geometry records: CONFIRMED.
- Two meshes and material names per model: CONFIRMED.
- Shared ordered 11-bone names and palettes sizes: CONFIRMED.
- Player-specific geometry/index differences: CONFIRMED.
- Complete skinning correctness: NOT YET CONFIRMED.
- Production decoder / app integration / GLB release gate: CLOSED.
