# PHASE400 — PES18 X360 Face animation transform and skinning validation

Date: 2026-12-25  
Branch: \`KeeyX-PES-New\`  
Status: **PARTIAL — animation-driven deformation not validated; production export gate remains closed.**

## Scope and preservation

This phase continues from the PHASE399 evidence already in this branch. It does not repeat the DT13 inventory, DT36 inventory, or PHASE396–399 audits. The only new source restoration is limited to the 184 Face paths pinned by the PHASE399 inventory: 181 Face GANI clips, two ASK files, and one FRIG file.

The source CPK is pinned by size (25,397,832 bytes) and SHA-256 (\`83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766\`). Selected source ranges, stored hashes, decompressed sizes, and output hashes are checked against the PHASE399 inventory before files are written. Selection is restricted to \`common/anime/FoxAnim/Face/\`; unrelated Hand and Body entries are not exported. Source restore CI uploaded the bounded source bundle successfully.

No production GLB, APK, roster, or XSave was modified. The CPU skinning runs are read-only experiments against an extracted FACE MODEL v19 sample.

## ASK and FACE v19 transform crosswalk

The bounded X360 layout parser confirms 31 named bone records and stable parent indices in both Face ASK files. Each file also contains a separate 32-row, four-float block after the bone records. The block is retained as opaque data: although the animation rows are identity-shaped, many render rows are not unit length, so this block is not accepted as a conventional normalized quaternion table. No values from it are used for pose or skinning.

The FACE v19 sample used for the experiment is model 100013. Its section-5 name table and section-0 transform records contain 40 named bones and 40 affine 3x4 matrices. The working hierarchy uses the explicit face-root alias \`skf_head\` to \`sk_head\`, with the facial head local transform computed relative to \`sk_neck\`. This root-relative composition is verified; the earlier suspected double-application of the neck transform was not present in the active skinning code.

A direct render-ASK to model-v19 comparison gives close orientation agreement for 23 mapped facial bones. Seven remain unresolved:
- Eyelids: \`skf_eyelid_t_r\`, \`skf_eyelid_t_l\`, \`skf_eyelid_b_r\`, \`skf_eyelid_b_l\`.
- Lower lip: \`skf_lip_b_l\`, \`skf_lip_b_r\`, \`skf_lip_b_c\`.

These are not patched by name-order guesses or hand-authored offsets. The 40-model-bone versus 31-animation-bone relationship is therefore a mapped subset, not a complete one-to-one rig equivalence.

## FACE v19 CPU skinning evidence

The selected 100013 model sample contains four mesh groups with 2,258 vertices total. The original position, four-lane index, and four-lane floating weight streams are used; every audited weight row sums to one within the parser tolerance, and each positive local index resolves inside its mesh palette.

Reconstructed hierarchy globals agree with the source-derived reference globals to a maximum matrix error of approximately \(1.76\times10^{-7}\). Neutral CPU skinning returns the source vertices with maximum drift approximately \(4.42\times10^{-7}\) m (RMS approximately \(1.07\times10^{-7}\) m). This is a useful rest/bind consistency check, but the inverse-bind construction is algebraically coupled to that check; it is not independent proof of animation transform semantics.

Earlier animation-driven trial decoders produced suspicious maximum displacements in the approximate 0.27–0.38 m range (including the previously reported 0.34087 m result). Per-bone isolation showed the \`skf_jaw\` rotation channel dominates the large shift in \`base_g_head_kutiake.gani\`; the seven ASK/render mismatches do not explain the dominant displacement by themselves. Alternative packed-quaternion axis interpretations change the result materially, so none of these deformations is accepted as valid.

## Raw Face GANI stream audit

The new evidence-only parser validates the X360 GANI magic, exact declared/physical file size, header and group offsets, descriptor counts, unique channel indices and data starts, bounded channel payloads, supported unit flags, and supported next-entry-offset values. It honours the unit \`IS_STATIC\` flag by reading exactly one key for static channels. Dynamic quaternion and vector tracks are parsed through their recorded delta stream/terminator. Quaternion components are retained as serialized \`Theta\`, \`Y\`, \`Z\`, and three sign bits; the parser deliberately does not assign those fields to XYZ or impose an angle convention.

Results across all 181 clips:
- 181/181 files structurally decoded; 10,679 channel descriptors; 206,684 raw keys under full stream parsing.
- 1,766 static channels; their unit flags are included in the static counts.
- Unit flags: \`0x01\` = 4,871 groups; \`0x05\` = 921 groups. No other unit flag values were observed.
- Segment types: QUAT (0) = 5,611; VECTOR3 (3) = 4,706; QUAT_DIFF (5) = 181; VECTOR_DIFF (6) = 181.
- The four raw frame-rate bytes are \`0A 00 00 00\` in all 181 clips. Their meaning remains unresolved; this is **not** asserted to mean 10 FPS.
- Candidate timebase checks: at 96 ticks/frame, 169 channels exceed the declared clip span (maximum excess 29,809 ticks); at 128, 15 channels exceed it (maximum excess 7,479 ticks); at 160, none exceed. The zero-overrun result at 160 does not prove that 160 is correct. A sample track in \`Base/base_g_head_kutiake.gani\` terminates at tick 4,607 for a 48-frame clip, close to 48×96, but this single track cannot establish a universal timebase.
- Packed-quaternion XYZ axis order and angle convention remain unresolved. The reference Fox animation template labels packed fields \`Theta\`, \`Y\`, and \`Z\`, while previous candidate decoders disagree about which component is reconstructed from the complement. Candidate output differences are too large to select one by visual magnitude alone.
- Vector scalar byte order/scale and translation units remain unverified for this X360 Face family. Raw vector decode is recorded as a candidate only.

The full per-clip hash/count summary is emitted as \`phase400-face-gani-raw-audit.json\` in the PHASE400 source-restore CI artifact. Parser regression tests cover static/dynamic quaternion and vector records, delta accumulation, exact file-size validation, unsupported flags, next-entry-offset rejection, and header/descriptor channel-count mismatch.


## Continued vector payload comparison — diagnostic only

A bounded companion audit now compares all 181 restored Face clips using the existing X360 descriptor parser. It examines IEEE half and float byte orders, Fox AnimHalf, the tight key stream, and two explicit byte-padding alternatives. The output is retained as `phase400-face-vector-semantics.json` in the source-restore CI artifact.

Results from the pinned source:

- 181/181 clips parsed; 4,887 vector channels; the candidate 96-tick/frame tight decode yielded 143,195 vector keys (429,585 scalar components).
- Big-endian IEEE half is currently the **least contradictory scalar candidate**, not an accepted runtime format: zero non-finite components, absolute p95 0.8027, p99 1.251, and 386 components above 100.
- Little-endian IEEE half produced 10,115 non-finite components and 95,296 components above 100. Fox AnimHalf candidates were also substantially more extreme; AnimHalf's exponent rebasing is not a physical-unit conversion.
- The 386 big-endian-half outliers are concentrated in component X and mainly the second decoded key (key-index counts: 374 at key 1, 10 at key 3, 2 at key 5), across 32 clips. Their interpretation remains open; they are not silently clipped or treated as a known sentinel.
- Tight records decoded 143,195 keys with zero non-finite components. The two global padding alternatives decoded only 125,172 / 125,630 keys and produced 4,634 / 4,705 non-finite components and 43,234 / 43,654 components above 100. A global padding byte is therefore rejected by the cross-clip evidence.
- Candidate terminal brackets in vector tracks occur in 138 channels across 60 clips at 96 ticks/frame (maximum 190 ticks), 10 channels across 8 clips at 128 (maximum 147), and none at 160. This is diagnostic only; zero overshoot at 160 does not prove that 160 is the engine timebase.

No vector byte order, world-unit scale, translation meaning, interpolation policy, or ticks-per-frame value is promoted to runtime semantics. In particular, no speculative `1/128000` metre scale is applied. The vector tracks are not yet fed into CPU skinning. The animation-driven 2,258-vertex gate remains blocked, and the seven render/model transform mismatches remain unresolved.

## Gate and next proof required

**Do not export or update production GLB/APK, roster, or XSave from this work.**

PHASE400 remains partial until all of the following are independently validated:
1. Resolve the ASK render-vs-animation quaternion basis for the seven mismatch bones.
2. Validate the quaternion field-axis/sign and angle convention against a known neutral and controlled Face clip, not by choosing the candidate with the smallest displacement.
3. Resolve whether the raw time field is ticks, subframes, or another clock; do not promote 96 or 160 to a global rate yet.
4. Establish vector endianness and world-unit scale against ASK/model reference transforms.
5. Re-run CPU skinning across the original 2,258 weighted vertices using the accepted transform and time semantics; check representative neutral, blink, mouth, brow, and jaw clips for plausible deformation and mesh-boundary continuity.

The current CI checks source restoration and parser regressions; they do not claim that animation-driven deformation is valid.


## Paired Face ASK layout diagnostic — evidence only

A new bounded parser now checks both pinned X360 Face ASK files independently. It confirms 31 named records, stable name order and parent indices, then records a separate 32-row block of four big-endian float32 values immediately after the 31 records. The block has 32 rows, matching the 32 units reported by the Phase399 Face FRIG; that count match is evidence for further investigation, **not proof that row N binds to FRIG unit N**.

Comparison results:

- The animation and render ASK have the same 31 names and parent indices.
- Three lower-lip XY tail values differ: `skf_lip_b_l` (0.161983 m), `skf_lip_b_r` (0.161983 m), and `skf_lip_b_c` (0.178907 m).
- All 30 nonzero rows in the animation block are exactly `(1,0,0,0)`. The render block differs in all 30 of those rows; only 11 of its 30 nonzero rows have a four-value Euclidean norm within 1e-4 of one.
- Because many render rows are not unit length, the block is **not accepted as a conventional normalized quaternion table**. Its semantics remain opaque; it may be a per-unit transform/basis representation, but no interpretation is promoted.
- The trailing four bytes after the block are `3f800000` in both files. They are retained as an uninterpreted float32 diagnostic.

The report is emitted as `phase400-face-ask-layout.json` in the bounded source artifact. Five parser regressions validate relative name offsets, parent cycles, opaque row retention, pair comparison, and truncated input handling. No table value is used for animation decode or skinning.

## Open vector-record marker observation

Across the restored Face source, 1,672 dynamic 16-bit VECTOR3 payloads are 14 bytes long and have byte 7 equal to the clip frame-count low byte. This correlation is recorded as an **unresolved byte-pattern observation**, not identified as a timestamp, pad, or scalar sentinel. A conditional one-byte skip at that location worsens the aggregate candidate decode (more outliers and non-finite values), so the parser is not changed on that basis. No timing or vector semantics decision follows from this marker.


## PHASE400 continuation — ASK/FRIG/FACE v19 and 2,258-vertex controlled-pose evidence (2026-12-26)

This continuation used the pinned Phase400 source-restore artifact and pinned FACE v19 player-100013 sample. It did not rerun the 181-GANI audit, the ASK parser regressions, or the previous Phase399 tests.

### Reproducible source and workflow

- Working branch: `KeeyX-PES-New`; probe commit: `09a9f5f8092097baa1dbb9c1fc495894500e126b`.
- GitHub Actions probe run `51843830289`: **SUCCESS**. Evidence artifact `17871491401`, SHA-256 `9d5b77c84e8b5b3352e442d3a41973b1e35d21fa57a2c2503fbbb5a351012b70`.
- Source hashes checked again: animation ASK `742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad`; render ASK `81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1`; FRIG `d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a`; decoded FACE model `e30a5f06f374115eb9fb6bd4b4c416a82a2b620ec6cace98b38b683da6b3ceb5`.
- The persistent summary is `docs/phases/data/PHASE400_FACE_TRANSFORM_AND_CONTROLLED_POSE_PROBE_20261226.json`.

### ASK 32×4 block and FRIG-unit hypothesis

The existing PHASE399 FRIG map was rechecked: 32 units, 59 channel descriptors, unit-to-ASK index/name identities are consistent, and ChannelIndex remains distinct from bone index. The ASK block also contains exactly 32 rows. Its first two rows are zero in both files; the animation ASK's remaining 30 rows are identity `(1,0,0,0)`. The render ASK has 30 nonzero rows, but only 11 have Euclidean norm within `1e-4` of one (nonzero row-norm range: 0.307499–1.377381).

The row sequence is consistent with the FRIG unit sequence as a candidate (root, head, then facial units), but row ordinal = FRIG unit ordinal is **not proven**. Because many render rows are not unit length, and because orientation comparisons do not fit a single convention, the four floats are not accepted as a conventional normalized quaternion table. No block semantics are promoted to runtime use.

### FACE v19 matrix comparison

The 40 MODEL v19 matrices were compared to both global and ASK-parent-local candidate transforms. The local candidate was computed by inverting the rigid 3×4 MODEL matrices and deriving each ASK bone's local transform from its ASK parent index. Across component permutations and both matrix orientations, the best render-block local quaternion hypothesis was:

- 29 nonzero bone comparisons;
- median angular error 13.340126°;
- p90 140.124911°; maximum 144.182594°;
- only 13/29 within 5° (11/29 within 1°).

The seven priority bones remain unresolved under this candidate:
- Eyelids: top-right 1.794145°, top-left 13.340126°, bottom-right 27.991515°, bottom-left 29.344362°.
- Lower lip: left 136.610873°, right 140.124911°, centre 143.422162°.

The earlier 23-close/7-unmatched interpretation was not independently reproduced by this stricter single-convention comparison. The mismatch may involve the different parent-space structures in the candidate render hierarchy (eyelids under eye helpers and lip bones under `skf_lip_volume`) versus the ASK hierarchy (eyelids under head and lower lip under jaw), but that is only a structural hypothesis. It is not a resolved retarget transform. The 3 lower-lip animation/render ASK XY discrepancies remain material: 0.161983 m (left/right) and 0.178907 m (centre).

### Full-face weighted skinning: controlled synthetic tests

A new evidence-only script, `tools/pes_model/pes18_face_multi_pose_diagnostic.py`, runs the original 4-lane weights and mesh palettes through the candidate v19 hierarchy. It checks every vertex in all four meshes for each pose: 1,374 + 134 + 40 + 710 = **2,258 vertices**. The maximum source weight-sum error was `2.0116568e-7`; all output positions were finite.

| Controlled pose | Vertices moved above 1 µm | Maximum displacement | RMS displacement |
|---|---:|---:|---:|
| Neutral | 0 / 2,258 | 3.4128e-7 m | 1.1077e-7 m |
| Blink (synthetic) | 149 / 2,258 | 0.002209 m | 0.000211 m |
| Mouth (synthetic) | 367 / 2,258 | 0.004218 m | 0.000562 m |
| Brow (synthetic) | 118 / 2,258 | 0.003599 m | 0.000205 m |
| Jaw (synthetic) | 1,228 / 2,258 | 0.020092 m | 0.006899 m |

This proves that the candidate hierarchy and original weighted vertex streams can produce finite, controlled deformation through the complete 2,258-vertex data set. The controls are synthetic local rotations; they are **not** decoded from the original GANI clips. Neutral rest identity is also algebraically coupled to the candidate inverse-bind construction, so it is a consistency check rather than independent proof of engine semantics. Mesh-boundary continuity has not been validated.

### Gate decision

PHASE400 remains **PARTIAL**. The 181-GANI structural audit, 31-bone ASK records, 32-unit FRIG map, 40 MODEL matrices, and complete synthetic 2,258-vertex skinning experiment are retained. However, the 32×4 block semantics, row-to-unit binding, the seven priority bone transforms, quaternion axis/sign and angle convention, vector units/timebase, real-GANI-driven deformation, and mesh-boundary continuity are still unproven. No production GLB/APK, roster, or XSave was changed; `main` was not touched. Do not promote this candidate to production.



## Additional PHASE400 basis rejection — render-parent and signed-axis tests (2026-12-26)

A further read-only probe tested the seven priority bones against the candidate FACE renderer parent map (including `skf_eye_l`, `skf_eye_r`, and `skf_lip_volume`) rather than only the ASK parent map. It also tested signed permutations of the three quaternion vector axes, both matrix orientations, and all four possible scalar-component positions.

- Workflow run `51844542725`: **SUCCESS**; artifact `17870104698`, SHA-256 `2186aa1d61e78cb17729c256c4f9030598b84b48b092044c48c46058a08376f1`.
- Using the ASK parent map, the best signed-axis convention remains 13/29 bones within 5° (median 13.340126°, p90 140.124911°, max 144.182594°).
- Using the candidate render parent map, the best signed-axis convention has only 1/29 within 5° (median 108.741366°, p90 134.828873°, max 146.442690°). The best direct-global signed-axis comparison has 0/29 within 5°.
- This rejects the simple explanation that the seven mismatches are caused only by using ASK parents instead of the known candidate render parents, or by a signed axis permutation. The render-parent hypothesis is not accepted as the answer; the 32×4 block semantics and row-to-FRIG binding remain unproven.

The evidence summary is updated in `docs/phases/data/PHASE400_FACE_TRANSFORM_AND_CONTROLLED_POSE_PROBE_20261226.json`. The successful signed-axis diagnostic is still evidence-only and does not change the PHASE400 gate decision: **PARTIAL**.


## PHASE400 continuation — X360 ASK record-stride and vector-marker hypothesis rejection (2026-12-26)

This read-only cross-check used the exact pinned animation/render ASK files and all 181 restored Face GANI clips. It does not change the parser's accepted runtime semantics.

### X360 ASK version-2 record boundary

Both pinned X360 ASK files have version 2, 31 bone records, and 1,827 bytes. The 28-byte record interpretation is independently confirmed by all 31 relative name pointers resolving to unique, terminated ASCII bone names and by the complete parent graph remaining in range and acyclic. The computed record end is byte 876; the 32-row × 16-byte block occupies bytes 876–1387; the four-byte trailer occupies 1388–1391; and the name buffer begins at byte 1392.

The 44-byte per-bone layout described in PES19/PES21 format discussions is **not compatible with these X360 files**: applying that stride/field layout produces invalid name pointers, invalid parent values, and non-finite or nonsensical position fields. Do not transplant that later-version layout into the X360 parser. This confirms the X360 28-byte record boundary; it does not assign semantics to the separate 32×4 block.

### 14-byte VECTOR3 byte-7 correlation

Across the 181 source clips, 1,672 dynamic 16-bit VECTOR3 channel payloads have exactly 14 bytes, and byte 7 equals the clip frame-count low byte in all 1,672 cases across 139 clips. This is retained as a byte-pattern correlation only. Byte 7 is also part of the tight-decoded second key's first half-float; it is not safe to classify it as padding or a marker.

A conditional one-byte shift of only these matching records was tested against the tight decode:
- Tight interpretation: 5,016 float components, zero non-finite values, 379 absolute values above 100.
- Shifted interpretation: 5,016 float components, 66 non-finite values, 517 absolute values above 100.

The shifted interpretation is rejected. The correlation's cause remains unresolved, so no timestamp, pad, scalar sentinel, or translation meaning is inferred from it.

### Decision

The accepted X360 28-byte record boundary and the rejected 44-byte / byte-shift alternatives are retained as parser-boundary evidence. The 32×4 block's mathematical meaning and row-to-FRIG binding remain unresolved; quaternion/vector/time semantics remain unaccepted; no source GANI deformation is certified. PHASE400 remains **PARTIAL**, the application playback gate remains closed, and no production asset or `main` branch is changed.

## Word16-BE GANI quaternion candidate and FRIG boundary recheck (2026-12-26)

A separate candidate reader consumes quaternion bits LSB-first within consecutive big-endian 16-bit words. Across the 181 pinned clips it decodes 4,871 dynamic channels and 921 static channels (134,437 keys); every dynamic quaternion track ends exactly at its declared frame count. base_normal.gani contains non-identity reference rotations and the NMdriverB channel is exactly 120 degrees. The jaw-opening and blink samples produce maximum rotation angles of 7.473 degrees and 25.011 degrees respectively. This strongly supports the bitstream candidate but does not prove the full engine transform convention.

The earlier large CPU displacement figures generated with LSB-per-byte decoding are withdrawn as invalid. The new decoder is evidence-only and leaves translations and playback disabled.

The FRIG unit region is corrected to 32 records x 32 bytes [176,1200), followed by a separate 748-byte Face constraint block [1200,1948) and the 31-entry bone table [1948,2200). ASK point-field interpretation and its signed-axis correspondence to FACE v19 remain diagnostic candidates; the lower-lip trio and several eye/brow anchors do not yet meet the residual threshold. PHASE400 remains PARTIAL.

## PHASE400 continuation — FRIG Face unit masks (2026-12-26)

The separate 748-byte FRIG Face block has now been decoded as four 32-wide binary membership masks. `Eyelid` selects orbicularis units 9/10 and eyelid units 15–18. `Mouth` selects jaw unit 2, lower-lip units 11–13 and units 19–30. `MirrorL` and `MirrorR` carry explicit left/right unit lists. Each mask is stored as a 4-byte name hash, 12-byte name field and 32 BE float32 values, all exactly 0 or 1. The first table entry is `Eye` with trailing float4 fields (0,0,0,1); its runtime purpose remains unassigned. The block is therefore no longer entirely opaque, but its engine-side constraint/blend/mirror semantics remain unresolved and these masks are not applied to playback.


## PHASE400 continuation — FRIG mask/GANI activity cross-check (2026-12-26)

The four 32-unit FRIG masks were compared against all 181 decoded GANI clips, using explicit FRIG unit groups and quaternion deltas from `base_normal.gani` (0.5° threshold). All 15 Add clips have their changed quaternion units covered by at least one of `Eyelid`, `Mouth`, `MirrorL` or `MirrorR`; none has an unmasked quaternion unit after excluding root, head-root and NMdriverB. `MirrorL` and `MirrorR` are disjoint 12-unit sets; `Eyelid` is contained within their combined 24-unit set.

The raw BE-half vector comparison (0.001 raw-unit threshold) reports unit 14 (`skf_glabella`) outside those masks in seven Add clips: `add_d_me_mihiraku`, `add_mayu_down/up`, `add_me_toji`, `add_miken_yose`, `old_add_metoji` and `old_add_mihiraki`. The vector delta is diagnostic only; no physical scale or runtime semantics is assigned. The cross-check is useful group-membership evidence, not proof of the engine's mask-application logic. PHASE400 remains PARTIAL and playback stays closed.


## PHASE400 correction — FRIG Face node includes an Eye child (2026-12-26)

The previous four-mask parser skipped the first 144-byte child and incorrectly described the header's first child offset 0x1c as a record width. The correct group header has five child offsets [0x1c,0xac,0x13c,0x1cc,0x25c]. All five children are 144 bytes: Eye, Eyelid, Mouth, MirrorL and MirrorR. The Eye membership vector selects units 3, 4, 5, 6, 9, 10, 14, 15, 16, 17 and 18, including skf_glabella unit 14.

The former seven-clip Glabella raw-vector exception was a parser/crosswalk omission, not an unassigned unit. With the Eye child included, the diagnostic raw-vector changes in those Add clips are covered by a known FRIG group. Vector values remain raw BE-half deltas only; no translation scale or timebase is asserted, and runtime application semantics remain unresolved. PHASE400 remains PARTIAL.
