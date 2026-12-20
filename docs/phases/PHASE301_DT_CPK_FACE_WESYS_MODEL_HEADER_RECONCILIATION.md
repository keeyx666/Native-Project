# PHASE301 — DT CPK FACE WESYS Header and MODEL Header Field Reconciliation

## Scope

FACE-only direct byte audit of complete FACE-high and hair-high control streams plus the FACE-high embedded-prefix variants. This phase corrects a version-labeling error introduced in PHASE300. No source assets were modified, no bytes were repaired, and no GLB was exported.

## Critical correction to PHASE300

PHASE300 described the complete hair-high controls as MODEL v16 and the FACE-high samples as MODEL v19. That distinction is **not supported by the raw headers** and must not be used.

Directly decoded complete streams from both families share the same first 16 MODEL bytes:

`4D 4F 44 45 4C 00 00 00 00 00 00 10 00 00 00 13`

As big-endian words:
- offset 0x08 = 0x10 in all 26 complete streams checked (24 hair-high + 2 face-high);
- offset 0x0C = 0x13 in all 26 complete streams checked.

Therefore, the earlier “v16 versus v19” wording conflated two separate header words. The available evidence does not establish that either word alone is a model-format version discriminator. PHASE300's family-version conclusion is withdrawn.

## WESYS wrapper comparison

The 16-byte WESYS wrapper is also structurally identical in layout across the complete controls and FACE samples:
- bytes 0–2: `01 10 01`;
- bytes 3–7: ASCII `WESYS`;
- bytes 8–11: big-endian compressed-size field;
- bytes 12–15: big-endian decoded-size field;
- zlib data begins immediately after the 16-byte wrapper.

The wrapper method is directly confirmed by 24 complete hair-high controls and 2 complete face-high controls. It is not a distinct v16/v19 wrapper format.

## Header-prefix comparison

The first 0x28 bytes of the decoded MODEL header are byte-identical between the representative complete hair-high sample (CPK 004/player 1080) and complete face-high sample (CPK 068/player 3214).

The header words from 0x28 onward differ because the pointer values and payload sizes differ. This is consistent with model-specific offsets, not evidence of separate version families.

## FACE-high stream population, refined

The 29 FACE-high files divide as follows:
- 2 complete streams with WESYS at offset 0;
- 2 incomplete streams with WESYS at offset 0;
- 22 incomplete streams with WESYS at offset 4096;
- 3 incomplete streams with WESYS at offset 8192;
- 2 zlib-error streams with WESYS at offset 4096.

This reconciles the aggregate classification (2 complete, 25 incomplete, 2 zlib errors) with the wrapper-offset distribution (4 at zero, 22 at 4096, 3 at 8192).

The two complete FACE-high samples remain player 3214 and player 881. The 24 complete hair-high samples are useful controls for the common wrapper/zlib method, but do not increase the number of complete FACE-high geometry samples.

## Size-field arithmetic

For WESYS-at-zero entries, the compressed-size field equals the bytes available after the 16-byte wrapper. This is true even for two FACE-high streams that fail to reach zlib EOF; equality of size fields does not prove stream integrity.

For WESYS-at-4096 or 8192 FACE-high entries, the declared compressed-size field equals file size minus 16, while the actual bytes after the embedded wrapper equal file size minus prefix length minus 16. Thus the declared field exceeds the available post-wrapper bytes by exactly the prefix length. The wrapper's size convention for embedded-prefix entries remains unexplained.

## Outcome and next gate

- Common WESYS wrapper/zlib method: validated on 26 complete streams across two asset families.
- Distinct MODEL v16/v19 format claim: withdrawn; raw header words are the same.
- FACE-high complete sample count: still 2.
- Embedded-prefix size convention: unresolved.
- No speculative prefix stripping, padding, decryption, or stream repair.
- Original assets unchanged; CI not run (local byte-level audit and documentation only).
- GLB export remains **BLOCKED**.
- PR #3 untouched and unmerged.
