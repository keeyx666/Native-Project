# PHASE271 — Vertex Vector and UV Sanity Checks

## Basis

PHASE270 established that the eight selected release models use a valid MODEL v19 Big Endian section/StructArray layout and that their geometry, face indices, mesh pointers, bone groups, and skinning weights pass structural validation.

The downloaded CI #41 artifact also permits direct inspection of the arm vertex streams. For `arm.model`, field type 2 decodes as finite XYZ positions with component range approximately -0.6122 to 1.3874; field type 3 decodes as unit-length normal vectors; field types 15 and 16 decode as unit-length tangent-space vectors; and field type 7 decodes as finite two-component UV values. Reading these streams as little-endian yields implausible/non-finite values, while big-endian gives coherent ranges and unit vector magnitudes.

## New checks

The probe now additionally:
- Requires position/normal/tangent/bitangent vector fields (types 2, 3, 15, 16) to use the observed triple-float32 format.
- Rejects non-finite vector components.
- Checks normal/tangent/bitangent magnitudes within 0.002 of unit length.
- Checks observed UV type 7 / double-float32 data for finite values and records its min/max.
- Reports vector component bounds and magnitude ranges in `model-structarray-probe.json`.

## Scope

These are data-integrity and format-consistency checks, not visual proof that the model is oriented, scaled, textured, or shaded correctly. The updated scanner has been committed to main; the new CI run is pending. Do not treat these added checks as CI-passed until a fresh artifact contains the updated vector/UV statistics.
