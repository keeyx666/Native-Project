# PHASE391 — PES18 MINI Patch Face Payload and Skeleton Source Audit

Date: 25 December 2026  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-PES-New  
Release tag: leeyx-body-v11

## Purpose and provenance

## Correction notice — first per-entry extraction is superseded

The first MINI.PATCH payload probe (workflow run `51727284306`, source commit `f077edc0daeeb264778070dc4c2a039c46397d86`) used the CPK TOC `FileOffset` directly as an absolute byte offset into the inner CPK. That is incorrect for these CPKs: the entry offset is relative to the CPK content base. The correct bounded absolute offset is `cpk_content_base(header_values, cpk_size) + FileOffset`.

Consequently, the first run's per-entry reads are **not valid payload evidence**. This invalidates the extracted sample bytes and hashes, the reported WESYS classifications, both `body.skl` byte/hash comparisons, and the first-run child-CPK result that labelled 109 face children `not_cpk_magic`. That 109-entry conclusion is withdrawn; those entries must be re-read before any classification. The first-run `status=complete` label must also not be treated as proof that all target payloads were resolved.

The container-level evidence remains valid: release asset identity/digest, ZIP member CRC checks, STFS Title ID/layout and checked block reads, complete inner-CPK SHA-256 values, and parsed CPK TOC/path metadata. The four inner-CPK size/hash/row-count table above is retained as container/TOC evidence only.

The probe was corrected in `_inner_cpk_entry_reader()` to add the content base with bounds checks. Both selected sample extraction and nested-child inspection now use that reader. Nested payload inspection also scans for a CPK header after a possible prefix and accepts only candidates whose directory TOC passes validation; unknown prefixes/codecs are not guessed. A corrected run is now in progress (workflow run `51730427714`, HEAD `d5739913f4195a263410b462becc67ef4d9c3bba` at the last status check); its results supersede the invalid per-entry findings above only after the job and artifact complete.

This phase follows the discovery that the release's \`MINI.PATCH.PES18.V1.zip\` contains a PES18 X360 STFS patch with a dedicated \`face.cpk\`. The patch was used as a lead for locating face models and a possible face-specific skeleton/animation package.

This is a **release overlay / community patch source**, not proof of the original retail base-game \`dt13_x36.cpk\`. Its files are not promoted to the base-game source set solely because the STFS Title ID matches PES18.

Release asset:
- Name: \`MINI.PATCH.PES18.V1.zip\`
- Size: 2,074,976,814 bytes
- Release SHA-256: \`992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d\`
- STFS Title ID: \`0x4A3007D3\`
- Selected packages use persistent STFS layout and content type 1.
- The embedded DpFileList selects nine extensionless STFS members; four were selected for bounded payload inspection: \`PATCH/dt80_100U_x36\`, \`PATCH/etc\`, \`PATCH/face\`, and \`PATCH/kit\`.

## Verified container and TOC inventory

The selected STFS members were streamed and ZIP CRC checked. Their inner CPK data was read through the STFS reader, with block SHA-1 checks, full inner CPK SHA-256 and CRC32 recorded, and CPK directory inventories parsed. This validates the container and TOC layers; the first run's individual entry payload reads are superseded by the correction notice above.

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

The first child scan reported 109 entries as `not_cpk_magic` and one as partial. That classification is withdrawn because it used the same incorrect direct `FileOffset` interpretation described in the correction notice. The valid evidence at this point is the TOC-level count of 110 child-`.cpk` paths; their payloads still require corrected reads and signature/TOC validation.

## Selected payload samples

The first run attempted nine sample paths, but all individual sample bytes/hashes and decoder classifications from that run are superseded by the offset correction notice. The CPK TOC still confirms the requested paths and their stored/extract sizes; it does not validate the bytes read at those paths. Corrected extraction must produce fresh hashes before these files can be classified.

## Two body.skl candidates — not a replacement source

The TOC identifies a `body.skl` entry in each package. The stored/extract sizes are directory metadata only (3,246 bytes in `etc.cpk`, 3,046 bytes in `kit.cpk`). The first run's extracted bytes, SHA-256 values, WESYS marker checks, and comparison against the dt32 wrapper are withdrawn because the read offsets were not content-base-adjusted. Do not pass these old samples to the SKL parser. Fresh corrected extraction and hash verification are required.

## Evidence gate

Confirmed:
- A PES18-title-ID MINI patch release overlay contains a dedicated face CPK with per-player face paths and model/material/texture entries in its TOC.
- Corrected workflow run `51730427714` completed successfully at source commit `d5739913f4195a263410b462becc67ef4d9c3bba`; artifact `17826668470` is pinned by SHA-256 `ec1ed1f37ab604ca0698583e2c990b98b14f4dc3487f3e7e173aed7389807ffa`.
- The corrected report has `execution_status=complete` and `evidence status=partial`; all 10 selected payload samples extracted successfully, with 0 unresolved selected payloads.
- The corrected nested scan parsed 282 of 283 child CPKs; one `dt80_100U_x36` child was skipped by the configured byte budget. All 110 face CPK children parsed their directory TOCs, with zero opaque, partial, or failed children.
- Across the 110 face CPK children, observed directory extensions are `.dds` (1,260), `.model` (441), `.mtl` (339), `.xml` (139), `.txt` (31), and `.db` (1). No child TOC contains a separately named `.skl`, `.ask`, `.frig`, `.gani`, or `.mtar` asset.
- The selected `dt80_100U_x36.cpk` exposes three `.gani` paths, all under `common/demo/anime/FoxAnim/FixDemo/Animations/` with demo Audi yell names. They are not player face animation clips, and their internal channel/keyframe semantics remain undecoded.
- The selected face sample `face.xml` was correctly read from its content-base-adjusted offset and decoded via CRILAYLA: 1,424 stored bytes to 2,438 decoded bytes, payload SHA-256 `d5827642db6f7be907aa865bbda03590281dfd9cd8623b661a7ff194ce3d333c`.
- The selected `face_high_x360.model` for player ID 105029 decodes from WESYS to 199,856 bytes with a `MODEL` header; this confirms a model payload, not a face skeleton or animation clip.
- `PATCH/etc` `body.skl` (3,246-byte wrapper) has SHA-256 `114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e`, exactly matching the pinned dt32 wrapper; its decoded 5,240-byte skeleton SHA-256 is `e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a`.
- `PATCH/kit` `body.skl` is a distinct 3,046-byte WESYS wrapper with SHA-256 `536c69e7843fefeb9ebc64ca38006695b01359e7119925cdda2ed52b85f28f52`; it decodes to 4,816 bytes with SHA-256 `6b0b37140c3fcf893589845734407e8b07a63dc8b40450bd2e217954203f9a10`. It remains an unpromoted 70-record variant, not a replacement for the dt32 body skeleton.
- The selected ZIP/STFS/inner-CPK container layers and directory inventories passed their recorded checks.
- The face TOC contains 110 entries whose paths end in `.cpk`; the corrected content-base reader subsequently parsed all 110 child CPK directories.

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

The corrected workflow artifact is authoritative for the bounded MINI.PATCH payload and nested-face-CPK findings. The one byte-budget-skipped dt80 child remains explicitly unresolved. The separate `content.rar` 36-package TOC search is being run by the `PES18 CPK TOC Database Recovery` workflow with an additional compact source-path index; no conclusion about `dt13_x36.cpk` inside that archive is made until that index is produced.
