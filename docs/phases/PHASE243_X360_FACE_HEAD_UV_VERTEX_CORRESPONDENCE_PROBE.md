# PHASE243 — UV-Based Cross-Player Face/Head Vertex Correspondence Probe

## Scope
A read-only UV correspondence probe was run across five successfully decoded X360 player models: 3214, 881, 100140, 100148, and 100117. The face and head meshes were tested separately.

For each model pair, every UV coordinate in the source mesh was matched to its nearest UV coordinate in the target mesh. The probe measured maximum UV distance and whether the mapping was one-to-one. This is a correspondence candidate based on UVs, not an anatomical guarantee.

## Results — Face mesh
- The face mesh UV mapping is effectively exact across the five samples (maximum nearest-neighbor distance approximately 1.7e-7).
- For pairs involving 3214 or 881, all 1,374 source vertices map uniquely into the target.
- Pair 100140 → 100148 and 100140 → 100117 maps 1,374 of 1,388 source vertices uniquely (98.99%); the 100140 mesh has additional UV entries.
- The reverse/smaller-to-larger mappings are one-to-one for the tested samples.
- UV-nearest mapping is not generally identical to raw vertex index order.

After applying UV-derived mappings, unordered triangle overlap is approximately 69.0%–72.6% for 3214 compared with the other four samples. Thus UV correspondence does not make the triangle topology identical.

## Results — Head mesh
- Head mesh UV coordinates match exactly or within float-rounding noise across all five samples (maximum distance 0).
- For pairs involving 3214, 881, 100148, or 100117, all 630 source vertices map uniquely.
- The 636-vertex 100140 sample maps 630 of 636 vertices uniquely into each 630-vertex sample (99.06%); six entries are additional/duplicate correspondence candidates.
- UV-nearest mapping is not generally identical to raw vertex index order.

After UV remapping, unordered triangle overlap is approximately 78.8%–82.6%. Topology is still not identical.

## Auxiliary meshes
Eyelash and eye-occlusion UVs contain repeated coordinates, so nearest-UV matching is not one-to-one for those meshes. The eye-occlusion UV set for sample 100117 also differs materially from the other four samples. No reliable auxiliary-mesh correspondence is claimed here.

## Interpretation boundary
This phase finds a strong cross-player UV-space correspondence candidate for the face and head meshes. It provides a defensible way to pair many vertices by texture coordinate, even where raw vertex ordering differs.

However:
- UV equality alone does not prove that a vertex represents the same anatomical point.
- UV seams, duplicated vertices, and player-specific topology edits can create ambiguous matches.
- Partial triangle overlap after remapping means the full mesh topology is not shared.
- No DIF vector has yet been assigned to a vertex, bone, or facial deformation.

## Gate status
- Five samples tested: CONFIRMED.
- Face UV correspondence: STRONGLY SUPPORTED, with a small extra-vertex subset in sample 100140.
- Head UV correspondence: STRONGLY SUPPORTED, with six extra entries in sample 100140.
- Raw vertex-index correspondence: NOT ESTABLISHED.
- Full topology equivalence after UV remapping: NOT ESTABLISHED.
- DIF-to-geometry semantic mapping: NOT PROVEN.
- Production decoder use of DIF: NOT AUTHORIZED.

## Next validation
1. Use only unambiguous UV matches to compare positions across players after a clearly documented rigid/scale registration.
2. Check UV seam and duplicate-coordinate cases explicitly rather than forcing arbitrary matches.
3. Test whether DIF records correlate with stable spatial regions only if independent evidence provides a mapping.
4. Keep the DIF payload opaque in production until semantic meaning is independently established.
