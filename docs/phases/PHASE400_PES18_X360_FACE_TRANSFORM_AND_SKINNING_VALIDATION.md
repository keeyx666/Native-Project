# PHASE400 — PES18 X360 Face animation transform and skinning validation

Date: 2026-12-25  
Branch: \`KeeyX-PES-New\`  
Status: **PARTIAL — animation-driven deformation not validated; production export gate remains closed.**

## Scope and preservation

This phase continues from the PHASE399 evidence already in this branch. It does not repeat the DT13 inventory, DT36 inventory, or PHASE396–399 audits. The only new source restoration is limited to the 184 Face paths pinned by the PHASE399 inventory: 181 Face GANI clips, two ASK files, and one FRIG file.

The source CPK is pinned by size (25,397,832 bytes) and SHA-256 (\`83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766\`). Selected source ranges, stored hashes, decompressed sizes, and output hashes are checked against the PHASE399 inventory before files are written. Selection is restricted to \`common/anime/FoxAnim/Face/\`; unrelated Hand and Body entries are not exported. Source restore CI uploaded the bounded source bundle successfully.

No production GLB, APK, roster, or XSave was modified. The CPU skinning runs are read-only experiments against an extracted FACE MODEL v19 sample.

## ASK and FACE v19 transform crosswalk

The two X360 Face ASK files decode to 31 named bones with parent indices, local XYZ translations, and XYZW quaternion records. The animation ASK stores identity rest quaternions; the render ASK carries non-identity render-orientation quaternions. Both files share the same 31-bone names, parent indices, and local positions.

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

## Gate and next proof required

**Do not export or update production GLB/APK, roster, or XSave from this work.**

PHASE400 remains partial until all of the following are independently validated:
1. Resolve the ASK render-vs-animation quaternion basis for the seven mismatch bones.
2. Validate the quaternion field-axis/sign and angle convention against a known neutral and controlled Face clip, not by choosing the candidate with the smallest displacement.
3. Resolve whether the raw time field is ticks, subframes, or another clock; do not promote 96 or 160 to a global rate yet.
4. Establish vector endianness and world-unit scale against ASK/model reference transforms.
5. Re-run CPU skinning across the original 2,258 weighted vertices using the accepted transform and time semantics; check representative neutral, blink, mouth, brow, and jaw clips for plausible deformation and mesh-boundary continuity.

The current CI checks source restoration and parser regressions; they do not claim that animation-driven deformation is valid.
