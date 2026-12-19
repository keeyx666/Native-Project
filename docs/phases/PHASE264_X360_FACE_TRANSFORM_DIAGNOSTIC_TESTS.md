# PHASE264 — X360 Face Transform Diagnostic Fixture and Unit Tests

## Added fixture coverage
Added `tools/pes_model/tests/test_x360_face_transform_diagnostic.py` with a synthetic three-bone affine fixture:
- `sk_neck` as an explicit root,
- `sk_head` with a local +0.1 Y translation,
- `skf_jaw` with a local −0.02 Y translation.

The fixture uses identity rotations to isolate hierarchy composition and provenance behavior. It is deliberately synthetic and is not presented as a recovered PES18 skeleton.

## Test cases
Nine unit tests cover:
1. Unknown parent relationships remain roots in the confirmed-X360 graph.
2. Hypothesis edges appear only in the separate diagnostic graph.
3. Confirmed parent × local composition produces the expected +1.1 Y head position.
4. Unknown parent names are reported and ignored rather than guessed.
5. Parent cycles are rejected.
6. Conflicting parent assignments are rejected.
7. Non-finite matrix values are rejected.
8. Matrices with a length other than 12 values are rejected.
9. Duplicate bone names are rejected.

## Execution result
Executed locally with Python unittest discovery:
- Tests run: 9
- Passed: 9
- Failed: 0
- Errors: 0

This validates the evaluator's input guards and the explicitly declared diagnostic composition convention on a synthetic fixture. It does not validate the PES18 X360 runtime's transform multiplication order or prove any X360 parent edge.

## CI
Added `.github/workflows/x360-face-transform-tests.yml` to run the same unittest discovery on pushes affecting the evaluator, tests, or workflow. A GitHub Actions run ID was not returned by the commit-run lookup at documentation time; therefore no CI success is claimed in this phase.

## Gate status
- Diagnostic evaluator unit tests: PASS locally (9/9).
- Synthetic transform composition: PASS.
- Confirmed X360 hierarchy source: still unavailable.
- Runtime matrix convention/multiplication order: still requires version-matched validation.
- Production decoder/runtime changes: none.
- Final skinned GLB export: remains blocked.
