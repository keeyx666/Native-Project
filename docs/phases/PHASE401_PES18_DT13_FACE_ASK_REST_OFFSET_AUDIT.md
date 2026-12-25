# PHASE401 — DT13 Face ASK Full XYZ Rest-Offset Audit

Date: 25 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Claude`  
Prior mapping phase: `PHASE400_PES18_PLAYER_100117_FACE_DT13_ASK_FRIG_CROSSWALK.md`

## Result

**The animation and render Face ASK v2 files both expose 31 source XYZ rest-offset vectors. Twenty-eight vectors are byte-value equal after binary32 decode; exactly three lower-lip vectors differ. The two variants have the same names and parent relationships.**

The three differences occur in `skf_lip_b_l`, `skf_lip_b_r`, and `skf_lip_b_c`. Their X/Y components differ, while their Z components are exactly equal between the two ASK variants. This extends Phase399's XY-only rest-offset comparison to the full inline XYZ vector.

This result does **not** prove full 3D orientation, bind matrices, coordinate basis, runtime parent semantics, actual face mesh skinning, or production readiness.

## Pinned DT13 sources

The direct Release asset was downloaded and verified by the workflow before any selected payload was read:

- CPK: `dt13_x36.cpk`
- Release: `leeyx-body-v11`
- Size: 25,397,832 bytes
- SHA-256: `83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766`

Only these three bounded payloads were exported separately after exact size and SHA-256 verification:

| Payload | Bytes | SHA-256 |
|---|---:|---|
| `face_anim_skel.ask` | 1,827 | `742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad` |
| `face_render_skel.ask` | 1,827 | `81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1` |
| `face_skel.frig` | 2,200 | `d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a` |

The Face ASK rest-offset probe reads only the two exact pinned ASK files. The FRIG payload is retained in the separate source-evidence artifact; this phase does not decode FRIG again. The workflow removes the downloaded DT13 CPK and working directory at the end.

## ASK structure checked

The two payloads use the pinned **PES2018 Xbox 360 big-endian ASK v2** layout. Do not substitute a generic PC PES19/21 `.ask` reader: the public PC-style readers use a little-endian header and 44-byte records, which do not match these exact X360 bytes.

For both pinned ASK payloads, the parser verifies:

- A 0x30-byte header, read as big-endian u32 values: version 2, bone count 31, reserved fields zero, pointer-data end `0x55C`, and root-parent sentinel `0xFFFFFFFF`.
- The 31-name NUL-terminated table begins at `pointer_data_end + 0x14 = 0x570` and ends exactly at the 1,827-byte file boundary.
- The 31-record table begins at `0x30`, uses 28-byte records, and ends at `0x394`.
- Records 0–29 correspond to child bone indices 1–30 in Phase399 name order; record 30 is the root record for bone index 0.
- All 30 child parent fields agree with the Phase399 ASK name/parent map.
- The root's parent is taken from the header sentinel. Its record's raw parent field is preserved separately and is not treated as the root's parent.
- Three inline big-endian float32 fields at record offset +8 are retained as the local-position/rest-offset XYZ values. The two trailing u32 fields in each record are preserved as raw metadata, not interpreted.
- The 30 nonzero record-pointer targets are strictly descending and lie after the record table but before `0x55C`. Their pointer-delimited spans are bounds-checked and SHA-256 hashed for both ASK variants.
- The two trailing big-endian `u32` record fields and the record's raw parent word are retained verbatim in the JSON/CSV evidence; they are not assigned meanings.

**Important boundary:** the pointer-delimited spans are opaque byte ranges only. The parser does not claim they are standalone per-bone quaternions, rotations, matrices, inverse-bind data, or renderer transforms. The 28-byte record table and the pointer-span boundary rule are validated on the exact SHA-pinned X360 v2 files; the pointer targets' runtime meaning remains open.

The preserved trailing fields have only three nonzero observations across the two files: root record tail word 0 is `0x3f800000` in both variants; animation `skf_eyelid_t_l` tail word 1 is `0x00760038`; render `skf_eyelid_t_r` tail word 1 is `0x0003c2f2`. All other trailing words are zero. These are raw values, not decoded flags or transform components.

## Animation vs render rest-offset comparison

The comparison uses the full inline XYZ values from each source ASK, matched by exact bone name and checked parent index. Delta is calculated as render minus animation.

| Bone | Parent index | Animation XYZ | Render XYZ | Render − animation XYZ | Delta length (source units) |
|---|---:|---|---|---|---:|
| `skf_lip_b_l` | 1 | `[-0.0125188464, -0.0845854506, -0.0184549838]` | `[0.0613259897, 0.0595864393, -0.0184549838]` | `[0.0738448361, 0.1441718899, 0]` | 0.161983313 |
| `skf_lip_b_r` | 1 | `[-0.0125188464, -0.0845854580, 0.0184529610]` | `[0.0613259934, 0.0595864393, 0.0184529610]` | `[0.0738448398, 0.1441718973, 0]` | 0.161983321 |
| `skf_lip_b_c` | 1 | `[-0.0148825701, -0.0932605788, -0.0000010129]` | `[0.0684733465, 0.0650417358, -0.0000010129]` | `[0.0833559167, 0.1583023146, 0]` | 0.178907327 |

The values are decoded float32 source values; the table displays them rounded for readability. All three rows have `delta_z = 0`. The remaining 28 of 31 rest-offset vectors compare equal across X, Y, and Z.

The same run also compared the 30 bounded pointer-delimited spans by size and SHA-256: **1 span is byte-identical and 29 differ** between animation and render ASK. The only identical span belongs to `skf_lip_b_l` and is 3 bytes long. This is a byte comparison only; it does not identify the spans as rotations, matrices, or per-bone bind transforms. The matching lower-lip XYZ positions therefore do not imply that their opaque pointer-delimited data is interchangeable.

The pointer-span size histogram is the same in both variants: 3 bytes × 2, 5 × 2, 13 × 6, 14 × 2, 15 × 5, 16 × 10, 19 × 2, and 20 × 1 (30 spans total). A naive interpretation of every 16-byte span as four big-endian float32 quaternion components was tested and rejected: none yields a unit-length quaternion in either variant. This only rejects that simple universal interpretation; it does not establish an alternative encoding.

The source-unit scale and coordinate basis are not proven here. The numeric delta lengths must therefore remain labelled **source units**; they must not be treated as verified metres or converted into renderer/world distances.

## Committed evidence and workflow

- Parser: `tools/pes_model/pes18_dt13_ask_rest_offset_probe.py`
- Parser regression tests: `tools/pes_model/tests/test_pes18_dt13_ask_rest_offset_probe.py`
- Direct DT13 workflow: `.github/workflows/pes18-dt13-animation-payload-audit.yml`
- Row-level snapshot: `docs/phases/data/PHASE401_DT13_FACE_ASK_REST_OFFSET_AUDIT.csv`

Final Phase401 workflow run `51792817553` completed **SUCCESS** on `KeeyX-Claude` and ran **27 tests**, including X360 v2 header/layout checks, rejection of the incompatible little-endian 44-byte PC layout, pointer-bound checks, raw record-tail preservation, the pointer-span size histogram, and the committed Phase401 CSV snapshot regression. It compiled the parser, verified the direct CPK and three pinned rig payloads, parsed both raw ASK variants, generated the XYZ/raw-record/pointer-span JSON/CSV, uploaded artifacts, and removed the source CPK from the runner.

Final run artifact: `pes18-dt13-animation-payload-audit`, ID `17851196960`, ZIP SHA-256 `9ce0a01a9c20ef8dbfe9f3fed74a1d5b542e2e6506b7dc45a7205a55c3989ed2`.

That artifact contains:
- `dt13-animation-payload-audit.json` — all selected DT13 payload hashes and bounded-read evidence.
- `dt13-face-ask-rest-offset-audit.json` — 31-bone XYZ comparison and explicit closed gates.
- `dt13-face-ask-rest-offset-audit.csv` — one row per bone; 31 rows total.

The committed CSV snapshot SHA-256 (LF-normalized) is `4a86206f0aa22e0a1197c2abc777818837470a5a229010d6555e3edbadf552b8`. The JSON audit from the final run has SHA-256 `01854442b60b2b05a11618280dcbb83f1dca62f7e3c703c327b07b020a3f8595`; the accompanying DT13 payload inventory JSON has SHA-256 `f306c411e3d637e08784d52f7e451c3c85624e589c005c68463642751aae4b2f`. The artifact CSV (CRLF) has SHA-256 `5dc6a4fa954be5034b9fcde6ae4748ee10816542a06aeedfbab9d2dd88017f84`.

The separate raw rig source artifact from the final run is `pes18-dt13-face-ask-frig-source-evidence`, ID `17850703114`, ZIP SHA-256 `b19e002e3c53740af206bac761a5278b283b78d985426fd4520a11a78f9dc44a`. It contains only the two ASK files and one FRIG file, not the CPK.

## Gate status

| Gate | Status |
|---|---|
| Direct DT13 CPK size/SHA verification | PASS |
| Two Face ASK payload size/SHA verification | PASS |
| X360 big-endian v2 header, 28-byte records, names and parent checks | PASS |
| 31 full XYZ rest-offset vectors extracted | PASS |
| 28 animation/render XYZ vectors equal | PASS |
| Three lower-lip XYZ differences isolated | PASS |
| Raw parent field and both trailing record `u32` values retained | PASS — raw only |
| 30 pointer-delimited spans range-checked and SHA-256 recorded | PASS — opaque bytes only; `skf_lip_b_l` equal, 29 different |
| Pointer-span rotation/quaternion/transform semantics | OPEN |
| Full 3D rest orientation and coordinate basis | OPEN |
| Animation ASK to render ASK bind equivalence | OPEN |
| Face MODEL palette to ASK bind-transform equivalence | OPEN |
| Renderer parent semantics | OPEN |
| Original 100117 face mesh posed skinning | NOT VALIDATED |
| Runtime animation timing/interpolation | OPEN |
| Production GLB/APK approval | NO |

## Decision and next evidence step

Keep the animation and render ASK variants separate. Do not copy either lower-lip offset set into the other variant, and do not resolve the difference by averaging or normalizing coordinates.

The next safe investigation is a format-specific, fixture-backed decode of the opaque pointer-delimited spans and the raw record-tail fields. Do not presume either is a quaternion or transform until each byte layout is accounted for. Only after their semantics are established can source orientation/bind transforms be compared with the X360 face MODEL palette. Actual 100117 face vertices and weights must then be used for posed deformation validation. Until those steps pass, all production gates remain closed.
