# PHASE381 — PES18 player 100117 face/hair structural and body.skl correspondence

Date: 2026-12-24
Source audit branch: `KeeyX-PES-New` (selectively integrated into `KeeyX-Claude`)

## Scope

Add a reproducible targeted audit for the face and hair assets under PES18 face CPK player directory 100117. The audit decodes each WESYS wrapper, validates FACE/HAIR MODEL v19 geometry and skinning structure with the existing PES18 model parser, and compares exact model bone names, active weight influences, body.skl parent chains, and MODEL matrices against inverse numeric body.skl payloads.

## Pinned sources

- dt32_x36.cpk: 267,567,962 bytes; SHA-256 4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b
- dt36_x36.cpk: 1,720,875,070 bytes; SHA-256 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347

The workflow obtains body.skl only from dt32 and exact 100117 face/hair MODEL files only from dt36. It archives source wrappers, face/hair MTL/XML, CPK inventory, and audit JSON for reproduction.

## What the audit can establish

- Source WESYS wrapper integrity and declared decoded size.
- PES MODEL v19 section/geometry/mesh/bone table structural validity.
- Vertex/triangle counts, local bone groups, and active weighted-bone names.
- Exact bone-name intersection with the PES18 body.skl.
- Whether body.skl parent ancestors of each matched face/hair palette bone are also present in that model's palette.
- Numeric crosswalk of MODEL 3x4 matrices to inverse same-name body.skl 3x4 payloads using the existing comparison routine.

## What remains blocked

Exact name matches and inverse-matrix numeric comparisons do not prove renderer parent semantics, transform spaces, or helper-bone runtime behavior. This audit does not decode original PES18 animation tracks and does not test posed deformation. It also does not establish that a separate head asset, alternate hair LOD, or boots asset is paired. The report keeps those gates false explicitly.

No GLB is generated, no player registry or roster is modified, and no Android production asset is changed. Player ID 100117 remains an evidence candidate only; this audit does not independently verify a visible human identity.

## Decision

Use the report to decide whether face_high_x360.model and hair_high_x360.model can be attached to the body.skl palette without inventing parent bones. Do not promote to production unless render-parent, helper-bone, original animation, head/LOD/boots, combined GLB, and Android Filament gates are all separately passed.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively mirrored from `KeeyX-PES-New`; its sources are the pinned direct PES18 Release CPK assets identified in the phase. The phase report and source-run artifact IDs are retained as provenance, not claimed as new target-branch results. Only the dedicated CI workflow runs on `KeeyX-Claude` can establish a fresh reproduction here. No source archive, extracted user game image, split archive, third-party patch, or unverified payload has been imported by this integration. The evidence remains diagnostic/read-only: it does not authorize production GLB/APK, player registry, roster, or career-save changes.
