# KeeyX Phase 185 — Controlled Body v11 Sample Pair Selection

## Objective

Select a conservative first FMDL/SKL sample for a future conversion proof, using evidence already present in the archive audits. This phase does not export or modify a model.

## Candidate selected for investigation

- FMDL: `common/arm.fmdl`
- Candidate SKL: `common/body.skl`
- Evidence: Phase 150 reports exact name coverage of **20/20** FMDL embedded bone names by `body.skl`.
- Evidence: Phase 179 confirms the updated per-mesh parser resolves active weighted vertex influences through the FMDL bone-group table to embedded bone names, and all active names in the archive have at least one supplied SKL candidate.

This is a strong sample candidate for a controlled proof because the FMDL has a complete exact-name candidate and is a common body-part asset. It is not an authoritative runtime pairing.

## Why this is not yet a validated pair

The existing Phase 150 result is a name correspondence result, not proof of the intended runtime skeleton. The Phase 179 archive-wide active-influence audit establishes candidate coverage but does not independently prove the intended pairing of this specific FMDL.

Still outstanding for this sample:
1. Extract the exact active influence names and local-slot-to-FMDL-bone mapping for every mesh in `arm.fmdl`.
2. Map each active name to exactly one record in `body.skl`; verify duplicate-name behavior and record uniqueness.
3. Compare the FMDL embedded parent references with SKL parent/index relationships without conflating SKL parent and render hierarchy.
4. Establish the coordinate basis and derive parent-local transforms from the model-space SKL matrices.
5. Construct inverse-bind matrices and verify that CPU skinning reproduces the source FMDL rest-pose vertices.
6. Verify at least one known articulated pose against a trusted export or runtime result.

## Controlled proof acceptance criteria

The sample can only be called a successful conversion proof if all of the following pass:
- Every nonzero vertex influence resolves through the FMDL bone group to one unique SKL record.
- No active influence is missing, duplicated ambiguously, or out of range.
- Joint hierarchy is acyclic and semantically justified.
- Rest-pose vertex parity is within a documented numeric tolerance.
- glTF joint-world × inverse-bind matrices satisfy the glTF bind contract.
- A known articulated pose produces validated deformation, not merely a structurally valid GLB.

## Decision

`arm.fmdl + body.skl` is selected as the **first investigation candidate only**. It is not approved for GLB export or runtime use. Do not use it as a basis for automatically assigning the other 108 single-candidate files, and do not resolve the 17 ambiguous accessory assets by assumption.

## Project impact

No GLB was generated. No player model was assigned to Master League. No runtime asset, APK, or `.Xsave` was modified.
