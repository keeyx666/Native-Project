# PHASE404 — PES18 X360 Face ASK 27-Entry Rest Quaternion Table

Date: 25 December 2026 (Asia/Jakarta)  
Branch: KeeyX-Claude  
Implementation: tools/pes_model/pes18_x360_ask_bind_quaternion_probe.py

## Result

**A 27-entry big-endian float32 quaternion-table candidate is bounded and normalized in both exact X360 ASK sources. The render ASK table matches 20 of 27 FACE MODEL local rotations at a 0.01-degree threshold when evaluated using the ASK parent graph. Seven entries remain unresolved.**

This table is distinct from the 30 variable-length pointer-delimited spans characterized in Phase401. It is a fixed-width region with an exact 27 × 16-byte layout.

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
| Candidate scalar layout | 4 × big-endian float32 |
| Candidate component order | xyzw |
| Candidate ASK indices | 2 through 28 inclusive |
| Prefix | 12 opaque bytes, 0x394–0x3A0 |
| Suffix | 12 opaque bytes, 0x550–0x55C |

All 27 float4 entries in both ASK variants are finite and unit length within 1e-4. The 27 names and indices are checked against the independently parsed ASK name/record table.

The animation ASK table contains 27 identity quaternions. The render ASK table contains non-identity rotations.

## Cross-check to FACE MODEL matrices

For each candidate entry, the probe compares the table quaternion with the quaternion reconstructed from the matrix-derived local rotation:

local = inverse(global(parent)) × global(child)

The root mapping skf_head to FACE MODEL sk_head is used only as an explicit candidate parent anchor. The local parent graph is read from the exact ASK record data.

| Variant | Entries | Compared against FACE local rotation | Matches within 0.01° |
|---|---:|---:|---:|
| Render ASK | 27 | 27 | 20 |
| Animation ASK | 27 | 27 | 0 |

For the render ASK, the seven remaining mismatches are exactly:
- Lower lip: skf_lip_b_l, skf_lip_b_r, skf_lip_b_c.
- Eyelids: skf_eyelid_t_r, skf_eyelid_t_l, skf_eyelid_b_r, skf_eyelid_b_l.

The lower-lip records are affected by the unresolved jaw/lip-volume parent choice. The eyelid records reference eye helper parents that are not represented as exact FACE palette matrix names. Their mismatches are not silently coerced.

A diagnostic comparison using the alternative editor/render-parent map does not improve the result: the ASK parent graph is the one that yields 20/27 exact local-rotation matches. This supports the ASK graph for this transform cross-check, but is not yet an engine-runtime hierarchy proof.

## Interpretation and limits

The fixed-width 27 × 16-byte area is a strong rest-quaternion-table candidate. The render variant is independently supported by 20 exact local-rotation comparisons to the 100117 FACE MODEL matrices. It does not establish every table entry's mapping, the quaternion convention used by GANI keys, or the complete transform contract for all 31 ASK bones.

Do not reinterpret the 30 pointer spans as this table. The spans remain opaque and separately bounded. The ASK still has 31 named records, while this fixed table has only 27 entries; the remaining root/jaw/tail/driver cases are not filled by invention.

## Gates

| Gate | Status |
|---|---|
| Exact ASK source hashes and v2 structure | PASS |
| 27-entry table bounds / fixed stride | PASS |
| 27 finite, unit-length entries in both variants | PASS |
| Table order matched to ASK indices 2–28 | PASS — candidate mapping |
| Render table local-rotation check | PASS — 20/27 |
| All 27 rest rotations explained | OPEN — 7 helper/parent exceptions |
| Full 31-bone ASK transform contract | OPEN |
| GANI quaternion axis/sign and animation basis | OPEN |
| Animation-driven 100117 mesh deformation | NOT VALIDATED |
| Production GLB/APK approval | NO |

No production asset, GLB, APK, roster, registry, or save data is modified.
