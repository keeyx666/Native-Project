# PHASE263 — Diagnostic X360 Face Transform Evaluator

## Change
Added `tools/pes_model/x360_face_transform_diagnostic.py`.

The tool accepts a JSON inventory of named 3×4 row-major matrices and parent-edge records. It evaluates two separate graphs:
1. `confirmed_x360_graph`: only edges explicitly marked `confirmed_x360`.
2. `hypothesis_graph`: confirmed edges plus edges marked `hypothesis` or `reference_only`.

Edges with unknown bones are reported as ignored. Bones without an accepted parent edge remain explicit roots/unknowns. Duplicate names, conflicting parents, non-finite matrix values, malformed matrix lengths, self-parenting and cycles are rejected.

## Transform convention
The diagnostic evaluator embeds each row-major 3×4 matrix in an affine 4×4 matrix and composes `parent_world × local`. This is a declared diagnostic convention, not a claim that the PES18 X360 runtime uses this multiplication order. The report explicitly records the convention and warns that runtime order and coordinate conversion still require independent validation.

## Safety boundary
- Read-only input; no source model is modified.
- No production decoder/runtime integration.
- No automatic parent inference from palette order, matrix similarity, or bone names.
- No GLB export.
- Hypothesis/reference edges never become confirmed X360 edges.

## Validation status
The evaluator implementation is committed. It has not yet been exercised against a complete, version-matched X360 parent table because that table has not been recovered. A representative fixture and automated tests are the next engineering step; until those pass, treat this as a diagnostic utility, not a validated production transform pipeline.

## Gate status
- Separate confirmed and hypothesis graph paths: implemented.
- Explicit unknown roots: implemented.
- Cycle/conflicting-parent/non-finite input guards: implemented.
- X360 parent-index source: still unavailable.
- Runtime transform multiplication order: still unverified.
- GLB export: remains blocked.
