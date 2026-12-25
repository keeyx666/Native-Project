# PHASE401 — DT13 Face ASK Full XYZ Rest-Offset Audit

Date: 25 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Update`  
Integrated source research: `KeeyX-Claude`; Phase399 inventory/source evidence: `KeeyX-PES-New`

## Result

**The two pinned Face ASK v2 files expose 31 source XYZ rest-offset vectors each. Twenty-eight vectors match exactly after binary32 decoding; exactly three lower-lip vectors differ.** The three changed vectors are `skf_lip_b_l`, `skf_lip_b_r`, and `skf_lip_b_c`. Their Z components are equal across animation/render variants; only X/Y differ.

This phase intentionally stops at bounded source XYZ extraction and comparison. It does not decode auxiliary byte blocks as quaternions, rotations, bind matrices or renderer transforms.

## Pinned source identity

DT13 CPK:
- Size: 25,397,832 bytes.
- SHA-256: `83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766`.

The two ASK payloads are independently pinned:
- `face_anim_skel.ask`: 1,827 bytes; SHA-256 `742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad`.
- `face_render_skel.ask`: 1,827 bytes; SHA-256 `81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1`.

The companion `face_skel.frig` is separately pinned at 2,200 bytes; SHA-256 `d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a`.

## ASK structure and parser checks

The parser verifies, for each ASK:
- Version 2 and 31 records.
- Record table at `0x30`, 28-byte stride, ending at `0x394`.
- Rest-data end at `0x55C` and name table at `0x570`.
- Name list matches the exact Phase399 31-bone order.
- Child records enumerate bone indices 1–30; root is stored as the final record (index 0) with the header parent sentinel `0xFFFFFFFF`.
- All 30 child parent indexes match the Phase399 ASK parent map.
- All inline XYZ float32 values are finite.
- The 30 child auxiliary pointers are strictly descending, bounded, and outside the record table. Per-bone auxiliary blocks are range-bounded and SHA-256 hashed only.

Input safety: the parser accepts only the `animation` and `render` variants, checks file size before reading, and reads at most the pinned size plus one byte. Tests reject wrong variant, malformed names/parents, non-finite vectors, bad root sentinel, non-descending pointers, and auxiliary pointers that overlap the record table or reach the data-end boundary.

## Full XYZ differences

Delta is calculated as render minus animation. Distances are **source units**, not metres or proven engine units.

| Bone | Parent index | Animation XYZ | Render XYZ | Delta XYZ | Delta length |
|---|---:|---|---|---|---:|
| `skf_lip_b_l` | 1 | `[-0.0125188464, -0.0845854506, -0.0184549838]` | `[0.0613259897, 0.0595864393, -0.0184549838]` | `[0.0738448361, 0.1441718900, 0]` | 0.161983313 |
| `skf_lip_b_r` | 1 | `[-0.0125188464, -0.0845854580, 0.0184529610]` | `[0.0613259934, 0.0595864393, 0.0184529610]` | `[0.0738448398, 0.1441718973, 0]` | 0.161983321 |
| `skf_lip_b_c` | 1 | `[-0.0148825701, -0.0932605788, -0.0000010129]` | `[0.0684733465, 0.0650417358, -0.0000010129]` | `[0.0833559167, 0.1583023146, 0]` | 0.178907327 |

The other 28 of 31 vectors match in XYZ. Keep the animation and render variants separate; do not average, normalize, or silently substitute the three lower-lip offsets.

## CI and reproducible evidence

The target-branch workflow is `.github/workflows/pes18-x360-phase400-source.yml`. It first restores only the 184 Phase399-pinned Face payloads and verifies every stored and decoded hash, then runs this Phase401 parser on the two extracted ASK files.

Final target-branch workflow run [51790886620 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51790886620):
- 52 tests passed across the bounded source extractor, Phase401 ASK parser, sparse CPK reader and CRILAYLA decoder.
- 184/184 selected decoded payload sizes and SHA-256 hashes matched independent Phase399 evidence: 181 GANI, 2 ASK, 1 FRIG.
- Total decoded Face output: 2,464,014 bytes; aggregate budget: 4 MiB.
- Phase401 output: 31 records, 28 equal XYZ vectors, 3 lower-lip differences.
- Downloaded CPK working source removed after the workflow.
- Artifact `pes18-x360-phase400-face-source`, ID `17849967957`, size 1,975,146 bytes, ZIP SHA-256 `736f7700c21d78d6af90326e36533cb0fbd0b970115513b73624d0d8145e94e4`.

Artifact includes the bounded source manifest, the 184 selected source payloads, and:
- `PHASE401_DT13_FACE_ASK_REST_OFFSET_AUDIT.json`
- `PHASE401_DT13_FACE_ASK_REST_OFFSET_AUDIT.csv`

The CPK itself is not included in the artifact.

## Gate status

| Gate | Status |
|---|---|
| Direct DT13 CPK size/SHA verification | PASS |
| Two Face ASK size/SHA verification | PASS |
| ASK v2 record/name/parent checks | PASS |
| 31 full XYZ rest-offset vectors extracted per variant | PASS |
| 28 animation/render XYZ vectors equal | PASS |
| Three lower-lip differences isolated | PASS |
| Auxiliary blocks range-checked and SHA-256 recorded | PASS — hashes only |
| Auxiliary rotation/quaternion semantics | OPEN |
| Full 3D rest orientation and coordinate basis | OPEN |
| Animation ASK vs render ASK bind equivalence | OPEN |
| Face MODEL palette to ASK bind-transform equivalence | OPEN |
| Renderer parent equivalence | OPEN |
| Original player 100117 face-mesh posed skinning | NOT VALIDATED |
| Runtime animation timing/interpolation | OPEN |
| Production GLB/APK approval | NO |

## Next safe investigation

Decode per-bone auxiliary blocks only with a separate fixture-backed format probe, proving field semantics and byte boundaries before calling any field a quaternion or matrix. Then cross-check the resulting transforms against the Face MODEL palette and use actual player 100117 face vertices/weights for posed deformation. Until those steps pass, all production gates remain closed.
