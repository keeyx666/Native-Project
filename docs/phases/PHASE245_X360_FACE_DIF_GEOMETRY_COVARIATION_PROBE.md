# PHASE245 — Exploratory DIF vs UV-Registered Geometry Covariation

## Scope
A read-only exploratory comparison was run on the five face models for which both the per-player FACE DIF payload and a successfully decoded X360 model were available: 3214, 881, 100117, 100140, and 100148.

Face vertices were paired to reference model 3214 by UV coordinates. A best-fit similarity transform (rotation, translation, uniform scale) was applied, and residual geometry summaries were calculated. The 33 DIF vector records were retained in their observed order. No record-to-bone or record-to-vertex mapping was assumed.

## Geometry registration
All five samples supplied 1,374 UV-matched face vertices for the comparison. Similarity-aligned position RMSE relative to 3214:
- 3214 reference: approximately 0.
- 881: 0.003639 model units.
- 100140: 0.003723 model units.
- 100148: 0.003092 model units.
- 100117: 0.003422 model units.

These values describe residual differences after alignment; they are not direct measurements of facial feature displacement.

## Exploratory covariation
Eight coarse residual-shape summary statistics were compared against all 99 DIF float components (33 records × 3 components) across the five samples:
- Maximum absolute pairwise correlation: approximately 0.979.
- Median absolute pairwise correlation: approximately 0.367.

However, there are only five independent player samples and 792 pairwise correlations were inspected. An exhaustive permutation check over all 120 player-label permutations found that the maximum absolute correlation under shuffled labels was at least as large as the observed maximum in 76.7% of permutations (92/120).

Therefore, the apparently high maximum correlation is not statistically persuasive; it is consistent with a multiple-comparison result from a very small sample. No specific DIF component or record can be claimed to track a geometry feature.

## Interpretation
This phase does not establish a DIF-to-geometry relationship. The five-sample dataset is too small for reliable component-level inference, and the tested shape summaries are deliberately coarse. The analysis is exploratory only.

No semantic label is assigned to the 33 records. In particular, they are not identified as morph targets, bone offsets, or facial animation channels.

## Gate status
- Five paired DIF/model samples analyzed: CONFIRMED.
- UV-matched face geometry registration: REPRODUCED for these five samples.
- Exploratory DIF/shape correlations calculated: YES.
- Observed maximum correlation independently meaningful: NO; permutation maximum test is non-significant.
- DIF record-to-geometry mapping: NOT ESTABLISHED.
- DIF semantic interpretation: NOT PROVEN.
- Production decoder use: NOT AUTHORIZED.

## Next validation
1. Obtain substantially more paired DIF/model samples before attempting component-level statistics.
2. Use a pre-registered, low-dimensional geometric measurement set rather than searching hundreds of pairwise correlations.
3. Validate any proposed relationship on held-out player models.
4. Prefer a documented DIF schema or independent consumer implementation when available.
