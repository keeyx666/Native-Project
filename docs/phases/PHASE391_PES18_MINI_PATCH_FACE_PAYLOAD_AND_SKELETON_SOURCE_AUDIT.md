# PHASE391 — PES18 MINI Patch Face Payload and Skeleton Source Audit

Date: 25 December 2026  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-PES-New  
Release tag: leeyx-body-v11

## Purpose and provenance

This phase follows the discovery that the release's \`MINI.PATCH.PES18.V1.zip\` contains a PES18 X360 STFS patch with a dedicated \`face.cpk\`. The patch was used as a lead for locating face models and a possible face-specific skeleton/animation package.

This is a **release overlay / community patch source**, not proof of the original retail base-game \`dt13_x36.cpk\`. Its files are not promoted to the base-game source set solely because the STFS Title ID matches PES18.

Release asset:
- Name: \`MINI.PATCH.PES18.V1.zip\`
- Size: 2,074,976,814 bytes
- Release SHA-256: \`992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d\`
- STFS Title ID: \`0x4A3007D3\`
- Selected packages use persistent STFS layout and content type 1.
- The embedded DpFileList selects nine extensionless STFS members; four were selected for bounded payload inspection: \`PATCH/dt80_100U_x36\`, \`PATCH/etc\`, \`PATCH/face\`, and \`PATCH/kit\`.

## Verified extraction

The selected STFS members were streamed and ZIP CRC checked. Their inner CPK data was read through the STFS reader, with block SHA-1 checks, full inner CPK SHA-256 and CRC32 recorded, and CPK directory inventories parsed.

| STFS member | Inner CPK | Size | SHA-256 | Directory rows |
|---|---|---:|---|---:|
| \`PATCH/dt80_100U_x36\` | \`dt80_100U_x36.cpk\` | 517,570,912 | \`151c7a6cb132442e6dfd38f9e378927dc567d4f64deefc509ec62f5fbe59b80f\` | 4,763 |
| \`PATCH/etc\` | \`etc.cpk\` | 2,355,784 | \`b8933b829f5e06bfd995cf45f5ff780b90b7f327a1b212dbf930b7a304511ed3\` | 145 |
| \`PATCH/face\` | \`face.cpk\` | 162,062,280 | \`fa80af8e5dfdcf86bca0b3ad9b5dfe56b49e337dc330f1c967013e227fa2778a\` | 619 |
| \`PATCH/kit\` | \`kit.cpk\` | 407,708,368 | \`6dad0c51248d11d64026a360332d4b9b5cab1bb9b035f45047231e7410329a21\` | 6,521 |

The source audit verified the PES18 STFS identity and CPK directory layers. That does not mean every individual payload is understood or usable.

## Face package findings

The selected \`face.cpk\` contains:
- 110 directory entries ending in \`.cpk\`
- 55 \`.model\`, 76 \`.xml\`, 113 \`.mtl\`, 247 \`.dds\`, and 16 \`.ini\` entries
- many per-player paths under \`common/character0/model/character/face/real/<player-id>/\`

The bounded child inspection read 138,777,728 bytes across the 110 child entries:
- 0 child CPKs reached a complete, usable CPK directory
- 109 child entries did not begin with the CPK magic and are classified as **opaque non-CPK-magic entries**
- 1 child (\`common/character0/model/character/face/real/1006.cpk\`) began sufficiently like a CPK to reach the parser, but its directory did not pass the usable-directory gate and remains partial

The 109 opaque entries are **not** labelled encrypted: the available evidence only says that their stored bytes do not begin with a recognized CPK header. No encryption key, codec, or alternate container format is inferred.

## Selected payload samples

The probe attempted nine bounded sample payloads:
- 8 extracted successfully
- 1 face XML sample did not match raw-size or zlib-size decoding and remains unresolved

Selected results:
- \`face_high_x360.model\` for player ID 105029 has a WESYS marker at byte offset 3 and a strict zlib payload. The decoded 3,151-byte content begins with \`<materialset>\`; it is a material-definition XML payload, **not a decoded face mesh or skeleton**.
- The sampled \`hair_d_x360.model\`, \`hair_high_x360.model\`, and \`oral_x360.model\` files do not have the known WESYS marker at the inspected wrapper position. They remain unclassified; they are not labelled encrypted.
- The sampled \`face.xml\` is 1,416 stored bytes versus 2,438 declared extract bytes. Its stored content did not pass the currently supported raw/zlib decoder. The stored hash/prefix is retained in the machine report after the evidence-status correction; no unsupported decompressor is guessed.
- The three \`.gani\` entries in \`dt80_100U_x36.cpk\` are under \`common/demo/anime/FoxAnim/FixDemo/Animations/\` and have demo scream filenames. They are demo animation files and are not treated as player facial animation clips.

## Two body.skl candidates — not a replacement source

Two files at the same CPK path were extracted from different patch packages:

| Package | Bytes | SHA-256 |
|---|---:|---|
| \`etc.cpk\` body.skl | 3,246 | \`1a9dd3a3edc7454a98638413032354f7b0c8ebf0b0b58bfa3184a3ea53e79a44\` |
| \`kit.cpk\` body.skl | 3,046 | \`da93a3d0977ff2b343fd778f55b80569fa351cb04c92036c7cd2a276fd31a4f5\` |

Neither extracted file has the known \`WESYS\` marker at bytes 3–7. Neither is byte-identical to the strictly validated dt32 source wrapper from PHASE386:
- dt32 source wrapper size: 3,246 bytes
- dt32 source wrapper SHA-256: \`114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e\`
- dt32 decoded body.skl SHA-256: \`e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a\`

Same path and a coincidentally matching size do not establish same content/version. The two patch copies are kept separate and are not passed to the strict WESYS SKL parser.

## Evidence gate

Confirmed:
- A PES18-title-ID MINI patch release overlay contains a dedicated face CPK with per-player face paths and model/material/texture entries.
- The selected STFS and inner CPK container layers were verified and their directory inventories parsed.
- The child \`.cpk\` entries were inspected within explicit byte budgets; their unresolved status is retained.
- A sample WESYS wrapper decodes to materialset XML, not mesh geometry.
- Both patch body.skl candidates differ from the exact dt32 source wrapper and lack the known WESYS marker.
- The available \`.gani\` samples are demo clips, not player-face animation evidence.

Not established:
- A matching original retail PES18 X360 \`dt13_x36.cpk\`.
- A PES18 X360 \`face_skel\`, \`face_anim_skel\`, or \`face_render_skel\` payload.
- A parseable face animation clip, its bone-index keyframe tracks, interpolation, or timing.
- A validated face-specific hierarchy/skin binding compatible with the dt36 face MODEL palettes.
- A non-bind-pose face deformation or full player head/body attachment.
- Any production Android/Filament player asset approval.

**No** player mapping, GLB, native application asset, APK payload, roster entry, or .Xsave content was changed by this phase. The output remains an evidence audit, not a production integration.

## Corrected report semantics

The first successful probe run recorded \`status=complete\` even though selected payloads and child CPKs remained unresolved. The report logic was corrected to keep execution status separate from evidence status:
- execution may be \`complete\` when the bounded probe ran and uploaded its report successfully
- evidence status must be \`partial\` while unresolved samples, opaque nested entries, failed child directories, or skipped budget entries remain

The subsequent workflow rerun is the authoritative report for the corrected status fields. This phase intentionally retains unresolved items as explicit blockers rather than converting them to false positives.
