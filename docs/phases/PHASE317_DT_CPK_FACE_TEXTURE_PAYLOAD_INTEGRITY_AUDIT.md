# PHASE317 — DT CPK FACE Texture Payload Integrity Audit

## Scope

Read-only audit of the texture companions shipped in the existing PHASE310 probe archive (ZIP SHA-256 `6256ae80face6a014e44eff48032033edb21993bbc689241d60c54e3dbcc60f9`). The archive was checked directly; no new download or source-asset modification was performed.

This phase corrects an earlier handoff note that described the probe as model-only. The ZIP actually contains 445 entries, including extracted FACE model files and per-player texture, MTL, and XML companions. The two complete model samples are CPK 068/player 3214 and CPK 094/player 881.

No Body Global data was used. No texture was rewritten, repaired, substituted, or exported. No GLB was emitted.

## Archive integrity and inventory

- ZIP CRC scan: passed (`testzip` returned no failing entry).
- Extracted FACE companion inventory: 29 each of `face.dds`, `face_normal.dds`, `face_specular_roughness.dds`, `eye_occlusion.dds`, `face.mtl`, and `face.xml`.
- The common texture `model/character/face/common/face_eyelash.dds` referenced by `eyelash_mat` is not present in this archive.

The ZIP-level CRC pass establishes that the archived extracted files match their ZIP records. It does not prove that every extracted payload is a valid game texture or that the upstream CPK extraction was semantically correct.

## Two complete FACE sample results

All WESYS candidates below have a 16-byte byte-zero wrapper. For strict success, compressed-size equality, zlib EOF, no trailing/unconsumed bytes, and decoded-size equality were checked.

| File | Player 3214 / CPK068 | Player 881 / CPK094 |
|---|---|---|
| `face.dds` | Strict WESYS pass; 512×512, DXT1, 10 mips | Strict WESYS pass; 512×512, DXT1, 10 mips |
| `face_specular_roughness.dds` | Strict WESYS pass; 512×512, DXT1, 10 mips | Strict WESYS pass; 512×512, DXT1, 10 mips |
| `face_normal.dds` | WESYS wrapper sizes match, but zlib fails with “invalid distance too far back”; only 17,266 decoded bytes emitted before the error | WESYS wrapper sizes match, but zlib does not reach EOF; 349,634 decoded bytes versus 349,680 declared (46 bytes short) |
| `eye_occlusion.dds` | 3,684 bytes; no byte-zero WESYS or DDS magic | 5,520 bytes; no byte-zero WESYS or DDS magic |
| `face.mtl` | Strict WESYS pass; 3,151 decoded bytes | Strict WESYS pass; 3,151 decoded bytes |
| `face.xml` | Strict WESYS pass; 1,494 decoded bytes | Strict WESYS pass; 1,494 decoded bytes |

The two successful diffuse/specular DDS textures have 512×512 dimensions, DXT1 format, and 10 mip levels. Their exact extracted-file SHA-256 values:

- CPK068/player3214 `face.dds`: `e71a1956487910c321f57c32f39ec2a8f703b0bf894c477df6768a463406c1ca`
- CPK068/player3214 `face_specular_roughness.dds`: `9a7d03ddcc648c89314975e162b60265df697ffd0600b2395045bcd435f852ca`
- CPK094/player881 `face.dds`: `ddda946a6799def51915055ccc5812f55ed6bebaa44462678f9a803708fce3e0`
- CPK094/player881 `face_specular_roughness.dds`: `69256f4c432889a21cb07be36989ac80d1461f74ca60e97ad45386cd7c16e395`

The normal-map partial outputs begin with a DDS header declaring 512×512, DXT5, and 10 mip levels, but their compressed streams do not satisfy strict integrity. The header alone is not permission to use the incomplete texture.

The two `eye_occlusion.dds` files are opaque at this stage: they do not start with WESYS or DDS magic. Their format/encryption/container convention is unknown. They are not treated as decoded textures.

## MTL/XML cross-check

Both MTL files decode strictly and have the same SHA-256:
`6cb3ef5175e335219b657902b3607ffe975fab0debd434c361adada635dd91c6`.

The decoded MTL confirms:
- `face_phong` and `head_phong` use local `face.dds`, `face_normal.dds`, and `face_specular_roughness.dds`.
- `eyelash_mat` references the absent common `model/character/face/common/face_eyelash.dds`.
- `eyeocclusion_lambert` references local `eye_occlusion.dds` and uses wrap for U and clamp for V.

Both XML files decode strictly and identify the model path pattern `./face_high_*.model` and material path `./face.mtl`. The embedded DIF payload is retained as opaque data; no new DIF semantics are asserted in this phase.

## 29-player population check

Across all 29 extracted FACE companion sets:

- All 29 `face.xml` files pass strict WESYS decompression.
- 24 `face.mtl` files pass strict WESYS decompression; five are non-WESYS at byte zero.
- `eye_occlusion.dds` is non-WESYS at byte zero in all 29 samples.
- `face_normal.dds` has only two byte-zero WESYS candidates; both fail strict completion (one zlib error, one missing EOF/46 decoded bytes).
- Other diffuse/specular candidates include both strict WESYS successes and non-WESYS/incomplete/error cases. No cross-player texture substitution is authorized.

Non-WESYS files are classified as opaque, not automatically corrupt. This audit does not attempt speculative decryption or infer an undocumented container.

## Gate decision

- Probe archive contains texture companions: CONFIRMED; previous model-only handoff description corrected.
- Diffuse and specular/roughness maps for the two complete samples: STRICTLY DECODED DDS.
- Normal maps for the two complete samples: NOT STRICTLY DECODED; blocked.
- Eye-occlusion maps: OPAQUE / FORMAT UNKNOWN; blocked.
- Common eyelash texture: NOT INCLUDED in the probe archive.
- MTL and XML references: STRICTLY DECODED and cross-checked.
- Final rendered material parity: OPEN.
- Matrix-space, hierarchy, and animated deformation: OPEN (PHASE316).
- GLB export: STILL BLOCKED.
- Original assets: UNCHANGED.
- PR #3: untouched and unmerged.

## Next evidence required

1. Obtain an authoritative complete source for the missing common eyelash texture and a valid FACE normal-map payload for the target player samples.
2. Establish the actual container/codec convention for `eye_occlusion.dds` without treating opaque bytes as a DDS.
3. Validate all texture dimensions, mip payload lengths, and material bindings in a renderer before claiming visual parity.
4. Continue the independent matrix/hierarchy proof. Texture readiness alone does not authorize skinned GLB export.


## PHASE318 correction — offset-aware WESYS scan

The PHASE317 statement that `eye_occlusion.dds` had no WESYS marker was based on a byte-zero-only check and is superseded by PHASE318. A full-file scan found six WESYS candidates whose wrapper begins at offset 4096; all six are incomplete. The other 23 files have no WESYS marker in the extracted bytes. Absence of this marker does not establish encryption or corruption.

The PHASE318 full-file scan also confirms that all 29 `face_normal.dds` candidates are incomplete or zlib-error streams: 22 incomplete and 7 zlib errors, with no strict-complete stream. See [PHASE318](PHASE318_DT_CPK_FACE_OFFSET_AWARE_TEXTURE_SEGMENT_AUDIT.md) for the exact offset counts, strict completion rules, and corrected sample-level findings.
