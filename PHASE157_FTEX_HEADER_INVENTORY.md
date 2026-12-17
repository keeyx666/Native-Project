# Phase 157 — FTEX Header Inventory

## Completed
- Added a read-only inventory tool for the supplied FTEX files.
- Recorded file size, SHA-256, magic, raw header fields, and candidate dimensions.
- Preserved raw field values instead of guessing codec or mip semantics.

## Validation boundary
This phase does **not** decode pixel payloads, identify a verified compression format, reconstruct mip levels, or associate FMDL material/shader records with texture files. Header field values and dimensions are candidates only.

## Next gate
Verify the FTEX header and payload format against a trusted parser/specification, decode one texture to PNG, then trace one FMDL material instance to its exact texture references. Do not use guessed formats for the player model.
