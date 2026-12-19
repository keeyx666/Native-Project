# PHASE254 — Five-Player Hair-High Skin and Topology Validation

## Scope
Read-only validation of decoded skin streams and triangle topology for the same five compact hair-high models: 1080, 2137, 3214, 881, and 922. The current diagnostic parser resolves per-mesh geometry data and bone-group palette sizes. No data is rewritten.

## Skin stream checks
All five models pass the same checks for both meshes:
- All decoded position and weight components are finite.
- No negative weight components were observed.
- Every vertex's four-component weight sum is close to 1.0.
- Hair mesh weight-sum range: approximately 0.99991637 to 1.00000012.
- Head mesh weight-sum range: approximately 0.99999909 to 1.00000012.
- Hair mesh local bone-index range: 0–10, within palette size 11.
- Head mesh local bone-index range: 0–3, within palette size 4.
- Active weighted influence lanes outside the corresponding palette: 0.
- Active weighted influence lanes: 794 for the hair mesh and 581 for the head mesh in each player model.

These checks validate numeric normalization and palette bounds only. They do not establish correct global-bone mapping, bind-pose matrices, or final deformation.

## Triangle topology checks
For every player:
- Hair mesh: 2,100 face-index values = 700 triangles.
- Head mesh: 1,716 face-index values = 572 triangles.
- Out-of-range face indices: 0.
- Triangles with repeated vertex indices: 0.
- Triangles with computed zero area at the current numeric precision: 0.

## Combined gate status
- Five models decode to two meshes each: CONFIRMED.
- Vertex/face index bounds: PASS.
- Triangle repeated-index and zero-area checks: PASS.
- Weight finite/nonnegative/sum checks: PASS.
- Local bone-index palette bounds: PASS.
- Global skeleton mapping and bind/inverse-bind semantics: NOT YET CONFIRMED.
- Material texture resolution and shader parity: NOT YET CONFIRMED.
- GLB export for diagnostic viewing: technically plausible as a next isolated validation step, but NOT RELEASE-APPROVED.
- Production decoder/runtime integration: NOT APPROVED.

## Next validation
1. Resolve local palette indices through each mesh's bone-group list to global bone IDs, then compare the resulting influence distributions.
2. Audit bone matrix and hierarchy semantics for this hair-specific 11-bone skeleton.
3. Verify texture/material bindings and render a diagnostic-only GLB outside production.
4. Keep the original extracted bytes and all unknown record fields intact.
