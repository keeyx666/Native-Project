# PHASE404 — PES18 X360 Face ASK Bind-Quaternion Table Cross-Check

Date: 25 December 2026 (Asia/Jakarta)  
Branch: KeeyX-Claude  
Implementation: tools/pes_model/pes18_x360_ask_bind_quaternion_probe.py  
Tests: tools/pes_model/tests/test_pes18_x360_ask_bind_quaternion_probe.py

## Result

**PASS — a 27-entry big-endian float32 quaternion-table candidate is bounded and normalized in both source-pinned X360 ASK files. The render ASK candidate matches 20/27 FACE MODEL rotations under the ASK-local parent graph and 23/27 when the same rotations are compared in a shared sk_head reference frame. OPEN — the remaining four eyelid rotations, translation-parent semantics, and the full 31-bone transform contract.**

The two counts are intentionally kept separate. The 23/27 score is rotation-only; it does not mean the lower-lip translation parent should be changed from skf_jaw to sk_head.

## Pinned sources

- FACE MODEL wrapper, player 100117: 131,446 bytes; SHA-256 c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29.
- Decoded FACE MODEL v19: 188,720 bytes; SHA-256 a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7.
- face_anim_skel.ask: 1,827 bytes; SHA-256 742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad.
- face_render_skel.ask: 1,827 bytes; SHA-256 81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1.

## Table candidate

| Property | Observed value |
|---|---|
| Start | 0x3A0 |
| End (exclusive) | 0x550 |
| Entry count | 27 |
| Stride | 16 bytes |
| Scalar candidate | 4 × big-endian float32 |
| Component-order candidate | xyzw |
| ASK indices | 2 through 28 in source name/record order |
| Prefix | 12 bytes at 0x394–0x3A0, retained opaque |
| Suffix | 12 bytes at 0x550–0x55C, retained opaque |

All 27 float4 entries in both ASK variants are finite and unit length within 1e-4. The animation ASK table contains 27 identity quaternions; the render ASK table contains non-identity values.

The candidate table occupies a fixed-width area of the ASK's bounded pointer-data region. The relationship between these 27 records and the 30 pointer-delimited spans from Phase401 has not been decoded. Do not claim that they are independent ASK sections or reinterpret the pointer spans wholesale as this table.

## Cross-check against FACE MODEL matrices

For each candidate entry, the tool converts the matrix-derived rotation to xyzw and compares it sign-invariantly to the ASK float4. The threshold is 0.01 degrees.

| Reference frame used for comparison | Entries compared | Matches |
|---|---:|---:|
| ASK-record parent-local: inverse(global(ASK parent)) × global(child) | 27 | 20/27 |
| Shared FACE root frame: inverse(global(sk_head)) × global(child) | 27 | 23/27 |

The three lower-lip bones — skf_lip_b_l, skf_lip_b_r and skf_lip_b_c — account for the increase from 20 to 23. Their render quaternion candidates align with the FACE MODEL rotation when measured in the shared sk_head frame. However, their ASK XYZ positions still cross-check more closely using skf_jaw as the parent. The evidence therefore does not justify replacing the translational parent with sk_head; rotation and position reference semantics remain incompletely resolved.

The remaining four mismatches are:
- skf_eyelid_t_r
- skf_eyelid_t_l
- skf_eyelid_b_r
- skf_eyelid_b_l

The tool also performs a matrix-parent search and emits the two best angular candidates per quaternion. These are ranked hypotheses only. For example, the lower eyelids have approximate sk_neck candidates in the rotation-only search, but their translation relationships do not establish sk_neck as the actual runtime parent. The upper lids do not match the standard xyzw candidate closely under the available matrix frames. An ad-hoc component swap can improve isolated rows but fails as a consistent table-wide convention and is not accepted.

## What this does and does not prove

The evidence supports a 27-entry render-ASK rest-rotation candidate and provides independent numerical matches for 23 entries in a common FACE root frame. It does not establish:
- the correct per-bone parent/helper frame for all 27 entries;
- the complete transform contract for ASK's 31 named bones;
- whether the opaque pointer spans carry additional rotation, scale, or helper data;
- the engine quaternion composition convention for GANI;
- translation units, vector basis, timebase, or interpolation;
- actual animation-driven skinning.

## Gates

| Gate | Status |
|---|---|
| Exact ASK source hashes and X360 v2 parser contract | PASS |
| 27-entry table bounds, finite values and unit lengths | PASS |
| Table order associated with ASK indices 2–28 | PASS — candidate mapping |
| Render rotation cross-check using ASK parent-local frame | PASS — 20/27 |
| Render rotation cross-check using shared sk_head frame | PASS — 23/27, rotation-only |
| Three lower-lip translation-parent semantics resolved | OPEN |
| Four eyelid/helper rotations resolved | OPEN |
| Relationship to 30 opaque pointer spans decoded | OPEN |
| Complete 31-bone ASK transform contract | OPEN |
| GANI-to-render retarget composition proven | OPEN |
| Animation-driven 100117 mesh deformation validated | NOT VALIDATED |
| Production GLB/APK approval | NO |

No production asset, GLB, APK, roster, registry, or save data is modified.
