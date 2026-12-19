# PHASE252 — Five-Player X360 Hair-High Structural and Payload Comparison

## Scope
Read-only binary comparison of the five hair-high models sharing a 64,848-byte decoded payload: players 1080, 2137, 3214, 881, and 922. Source files came from Face CPK Extraction Probe run #6. Each WESYS payload was decoded independently using the existing strict wrapper checks; source files were not modified.

## Decode and identity
All five:
- pass WESYS compressed-length, zlib EOF, and declared decoded-size checks;
- decode to 64,848 bytes;
- begin with `MODEL\0\0\0`;
- have distinct decoded SHA-256 hashes.

Thus they are same-size members of one structural subtype, not duplicate files.

## Root-array structure
All five share the same 11-section root-array layout:
- section 0: 3 records × 4 bytes;
- section 1: 2 records × 20 bytes;
- section 2: 3 records × 8 bytes;
- section 3: 3 records × 28 bytes;
- section 4: 2 records × 24 bytes;
- section 5: 11 records × 4 bytes;
- section 6: 2 records × 4 bytes;
- section 7: 2 records × 4 bytes;
- sections 8, 9, and 10: empty arrays.

The section-array base and record-array boundaries are identical across all five payloads.

## Section-byte comparison
The raw byte ranges occupied by the root arrays for sections 0, 1, 3, 4, 5, 6, and 7 are identical across all five decoded payloads. Sections 8–10 are identically empty in their validated array headers. Section 2 differs: players 1080 and 2137 share one section-2 byte signature; players 881 and 922 share a second section-2 byte signature; player 3214 has a third section-2 byte signature.

The full decoded payloads differ substantially: comparing each model with 1080 shows approximately 29,849–32,343 differing bytes across the 64,848-byte payload. The differences are distributed across many ranges, so these are not merely isolated header or metadata edits.

## Interpretation boundary
- A common structural layout and identical root-array records are established.
- The distinct full payloads establish that the models are not byte-identical.
- The differing payload regions have not yet been assigned to vertex positions, normals, UVs, skin weights, material data, or other specific streams in this phase.
- The section 2 record semantics remain unproven.
- No claim of identical geometry, rig, materials, or animation compatibility is made.

## Correction to PHASE250
The compact 64,848-byte hair-high cluster contains **five** models, not four: 1080, 2137, 3214, 881, and 922. PHASE251 already records the corrected count; this phase supplies the byte-level comparison.

## Gate status
- Five independent WESYS decodes: CONFIRMED.
- Same decoded size and root-array structure: CONFIRMED.
- Sections 0, 1, 3–7 raw array bytes identical: CONFIRMED.
- Section 2 raw array bytes identical across all five: NO.
- Full decoded payloads identical: NO.
- Mesh/vertex/skin semantics of differing regions: NOT YET ESTABLISHED.
- GLB export or production decoder change justified: NO.

## Next validation
1. Parse section 1 geometry records and section 4 mesh-definition records into named fields using the established big-endian layout.
2. Resolve their relative offsets to the vertex/index streams and compare per-mesh stream lengths and hashes.
3. Decode only fields whose record layout is independently established; retain unknown bytes in the report.
4. Validate positions, normals, UVs, indices, and skin streams before any GLB export.
