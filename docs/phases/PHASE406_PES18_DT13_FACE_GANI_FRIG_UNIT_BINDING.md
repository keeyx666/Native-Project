# PHASE406 — PES18 X360 Face GANI Group to FRIG Unit/Bone Binding

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Update`  
Verified implementation HEAD: `4b327a8d0abb9265c3f7dcbbebe1a21cc23ebadb`

## Result

**GANI group → FRIG unit → ASK bone mapping: PASS for all 181 pinned Face clips.**

The audit resolves the previous open question about whether each GANI track group is the same indexed unit in the Face FRIG. It does so using the actual group descriptors and their channel-index membership, not by guessing a bone name from the opaque 32-bit track hash.

- 181/181 pinned GANI source files restored and SHA-256 verified.
- 181/181 clips contain all 32 groups with exact, same-index channel-set matches to the 32 FRIG units.
- All 59 channel IDs (0–58) are covered exactly once in each clip.
- Every GANI group hash is stable at its group index across all 181 clips.
- The 32 group hashes are unique within the rig.
- The 31 non-root FRIG units resolve to their explicit ASK bone index and name.
- Group 0 is the separate root-motion unit, not a skinned bone. Its hash `0xd3c3ff90` matches the known Fox StrCode32 reference value for `RIG_ROOT`.

The mapping is based on the exact Phase399 FRIG channel-map snapshot and pinned Phase399 GANI byte counts/SHA-256 values. The report deliberately keeps `track_hash_to_bone_name_hash_semantics_verified=false`: facial group hashes remain opaque identifiers and are not treated as name hashes.

## Verified group map

| GANI group | FRIG unit | ASK bone | Channel IDs |
|---:|---:|---|---|
| 0 | 0 | Root motion (`RIG_ROOT`; not skinned) | 0–1 |
| 1 | 1 | `skf_head` | 2–3 |
| 2 | 2 | `skf_jaw` | 4 |
| 3 | 3 | `skf_brow_o_l` | 5–6 |
| 4 | 4 | `skf_brow_o_r` | 7–8 |
| 5 | 5 | `skf_brow_i_l` | 9–10 |
| 6 | 6 | `skf_brow_i_r` | 11–12 |
| 7 | 7 | `skf_nasolabialfold_t_l` | 13–14 |
| 8 | 8 | `skf_nasolabialfold_t_r` | 15–16 |
| 9 | 9 | `skf_orbicularisoculi_b_r` | 17–18 |
| 10 | 10 | `skf_orbicularisoculi_b_l` | 19–20 |
| 11 | 11 | `skf_lip_b_l` | 21–22 |
| 12 | 12 | `skf_lip_b_r` | 23–24 |
| 13 | 13 | `skf_lip_b_c` | 25–26 |
| 14 | 14 | `skf_glabella` | 27–28 |
| 15 | 15 | `skf_eyelid_t_r` | 29 |
| 16 | 16 | `skf_eyelid_t_l` | 30 |
| 17 | 17 | `skf_eyelid_b_r` | 31 |
| 18 | 18 | `skf_eyelid_b_l` | 32 |
| 19 | 19 | `skf_nose` | 33–34 |
| 20 | 20 | `skf_nosewing_l` | 35–36 |
| 21 | 21 | `skf_nosewing_r` | 37–38 |
| 22 | 22 | `skf_cheek_l` | 39–40 |
| 23 | 23 | `skf_cheek_r` | 41–42 |
| 24 | 24 | `skf_cheek_s_l` | 43–44 |
| 25 | 25 | `skf_cheek_s_r` | 45–46 |
| 26 | 26 | `skf_lip_t_l` | 47–48 |
| 27 | 27 | `skf_lip_t_c` | 49–50 |
| 28 | 28 | `skf_lip_t_r` | 51–52 |
| 29 | 29 | `skf_lip_s_l` | 53–54 |
| 30 | 30 | `skf_lip_s_r` | 55–56 |
| 31 | 31 | `NMdriverB` | 57–58 |

All 31 non-root rows have an explicit ASK bone index in the FRIG crosswalk. This closes the GANI group-index to Face FRIG/ASK identity mapping; it does not by itself prove the runtime transform or skinning interpretation of every helper node.

## Implementation and regression

- `tools/pes_model/pes18_dt13_face_gani_unit_binding_audit.py` — independently validates pinned source hashes, GANI group-table bounds, unique channel partition, same-index FRIG unit sets, channel types, stable group hashes, and unique group hashes.
- `tools/pes_model/tests/test_pes18_dt13_face_gani_unit_binding_audit.py` — regression cases for the full mapping contract, channel-set mismatch, reordered groups, unstable hashes, and hash collisions.
- `.github/workflows/pes18-x360-phase400-source.yml` — runs PHASE406 after source restoration and PHASE402 decode; outputs JSON/CSV alongside the bounded source audit artifact.

Local regression set: 5/5 passed. The corrected branch test fixture also ran in GitHub Actions.

## CI and artifact

PHASE400/401/402/406 workflow run **#26**, run ID `51844892653`: **SUCCESS** on the implementation branch. All steps passed, including compile/tests, pinned DT13 restore, PHASE401 ASK check, PHASE402 decode, PHASE406 full binding audit, artifact upload, and cleanup.

Artifact ID: `17871426691`  
Artifact ZIP SHA-256: `ab76a20ccce4e980c030b0da0e658a900a1e92bc9c8e4d97fb514122787b8d52`  
PHASE406 JSON SHA-256: `33ed2f3ec6d1f87f2d53573f81635a95ec9642047c96cf631541da249de853a3`

The artifact contains:
- `PHASE406_FACE_GANI_FRIG_UNIT_BINDING.json`
- `PHASE406_FACE_GANI_FRIG_UNIT_BINDING.csv`
- existing PHASE401/402 reports and the hash-pinned Face ASK/FRIG/GANI source files.

## Remaining gates — still not production-ready

PHASE406 resolves the GANI group/bone identity mapping only. It does **not** verify:

- facial track hash string semantics (only group stability/uniqueness; root hash has a known StrCode32 match);
- packed quaternion convention, interpolation or engine timing;
- ASK pointer-span semantics or full 3D rest orientation;
- player 100117 renderer parent and complete transform/bind space;
- actual 100117 face-mesh deformation under decoded animation;
- runtime playback in PES2018 or production GLB/APK approval.

The earlier common/player FACE cross-check and the `skf_cheek_l` vertex-857/858 discrepancy remain open. Do not move this result into production skinning or change production assets on the basis of PHASE406 alone.

## References

- The public `pes-gani` reader documents Fox StrCode32 as CityHash64 v1.0.3 with Konami seeds and includes known hash test vectors: https://github.com/jhnzbdev/pes-gani/blob/master/pes_gani/foxhash.py
- Its format notes also explain that channel IDs identify track-unit channels and that FRIG maps units to bones; this is contextual community research, while the 181-clip binding result above is verified against the project's own pinned Face sources and FRIG crosswalk.

