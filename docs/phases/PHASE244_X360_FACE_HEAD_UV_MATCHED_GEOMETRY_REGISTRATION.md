# PHASE244 — UV-Matched Face/Head Geometry Registration

## Scope
A read-only geometric registration probe was run using five decoded X360 player models: 3214, 881, 100117, 100140, and 100148. Model 3214 was used as the reference. Face and head vertices were paired by nearest UV coordinates, retaining only matches within 1e-5 UV distance. A best-fit similarity alignment (rotation, translation, and uniform scale) was then computed to compare positions. This is a geometric correspondence test, not a DIF decoder.

## Face mesh results
- All 1,374 reference face vertices in model 3214 found a UV match in each of the other four samples.
- Each match was one-to-one for the tested pairs.
- Maximum UV distance was at most approximately 1.69e-7.
- After similarity registration, position residual RMSE was:
  - 100117: 0.00590 model units.
  - 100140: 0.00663 model units.
  - 100148: 0.00540 model units.
  - 881: 0.00650 model units.
- The 100140 face mesh has 14 additional vertices beyond the 1,374 matched reference vertices; 100148 has one additional vertex.

## Head mesh results
- All 630 reference head vertices in model 3214 found a UV match in each of the other four samples.
- Each of these 630 matches was one-to-one.
- Maximum UV distance was zero or within float precision.
- After similarity registration, position residual RMSE was:
  - 100117: 0.00463 model units.
  - 100140: 0.00600 model units.
  - 100148: 0.00456 model units.
  - 881: 0.00388 model units.
- The 100140 head mesh has six additional vertices beyond the 630 matched reference vertices.

## Interpretation
The UV-matched face and head positions remain close after a best-fit similarity alignment. This supports a useful cross-player correspondence for the matched face/head vertices, stronger than relying on raw vertex index order.

It does not prove identical anatomical semantics for every UV match. UV seams, duplicated vertices, and extra player-specific vertices remain possible. The registration also removes global rotation, translation, and scale, so the reported residuals represent remaining shape differences after that alignment.

## DIF boundary
This phase did not establish a mapping from any of the 33 FACE DIF vector records to:
- a face/head vertex,
- a bone palette entry,
- a spatial region, or
- a facial deformation channel.

No DIF semantic conclusion is drawn from the geometry registration. The DIF payload remains opaque for production use.

## Gate status
- UV correspondence for 1,374 face vertices: STRONGLY SUPPORTED across these five samples.
- UV correspondence for 630 head vertices: STRONGLY SUPPORTED across these five samples.
- Similarity-aligned face/head geometry: QUANTIFIED; residuals remain nonzero.
- Full topology equivalence: NOT ESTABLISHED.
- DIF-to-geometry mapping: NOT ESTABLISHED.
- Production decoder use of DIF: NOT AUTHORIZED.

## Next validation
1. Determine whether matched geometry residuals have stable spatial structure across more player pairs.
2. Inspect whether the 33 DIF vectors covary with independently measured geometric shape changes across the available players, without assuming a bone or vertex mapping.
3. Require independent evidence before naming the DIF records as morph vectors or using them in a runtime pipeline.
