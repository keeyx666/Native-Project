# PHASE398 — PES18 Release Face-Rig Source Completeness Check

Date: 25 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-PES-New`

## Outcome

**Release-source search complete for the assets and directory tables enumerated below. No same-version PES2018 Xbox 360 player-face animation rig or clip was recovered. The face-animation production gate remains BLOCKED.**

A newly noticed Release asset, `0.zip`, does contain `face.skl` and `facial.fmdl`, but the `face.skl` payload is byte-identical to the previously audited legacy Body Global Model v11 reference. It is not new PES18 X360 source evidence and is not promoted to production.

## 1. Exact `0.zip` source verification

Release asset: `leeyx-body-v11 / 0.zip`

| Property | Verified value |
|---|---|
| Archive size | 2,798,624 bytes |
| Archive SHA-256 | `04d642ba059d6912b5e0423793b9fcc8fb56e2b6f87938f4fab1c52bbd661699` |
| ZIP integrity | All member CRCs verified |
| Members | 69 |
| `.fmdl` members | 63 |
| `.skl` members | 5 |
| Other member | 1 BIN file |

The targeted audit downloaded the exact Release asset, checked its full size and SHA-256 against the Release manifest, verified ZIP CRC integrity, and hashed the five skeletons plus `facial.fmdl`.

| Member | Bytes | SHA-256 |
|---|---:|---|
| `face.skl` | 3,409 | `869d1c481cd311444734e91764c9713f52fe994db5eb616b416dfe8793e2c11b` |
| `body.skl` | 12,560 | `1202802a485a728a87fbe672bc83a1bf5acbef6ef2833600d85e75880f949070` |
| `boots.skl` | 276 | `826647bf1febf9cb28dfcfcc922c7a38e3000df882ff2ee93330a8c5f66ef9ae` |
| `hand_l.skl` | 1,730 | `e6973b89b8a99eb476cac345a823b5b1c0961c774d8498276eaab2a3f550fe22` |
| `hand_r.skl` | 1,730 | `c33ea17a409fea3a61a72505e56eba0cb013504bce9c0247b766d693dbe10d7a` |
| `facial.fmdl` | 141,087 | `cabf868c5d45d3f488e68208089d781cb8125be523b6b1f245c46a948fbaa1ca` |

### Decisive identity check

The `0.zip` `face.skl` SHA-256 exactly equals the file audited in PHASE214:

- Legacy comparison path: `Assets/pes16/model/character/common/face.skl`
- Previously audited size/hash: 3,409 bytes / `869d1c481cd311444734e91764c9713f52fe994db5eb616b416dfe8793e2c11b`
- Result: **exact byte-for-byte match**.

The existing PHASE214 parser audit for that exact hash records a 12-byte header, 49 records of 56 bytes, 49 non-empty names, in-range parent indices, no parent cycles, and finite transform values. PHASE215 maps the previously audited `facial.fmdl` bone names to this legacy `face.skl`; it also records an FMDL/SKL hierarchy discrepancy. This is useful legacy reference evidence only. The identical `face.skl` bytes do not establish matching PES18 X360 version, rig semantics, or animation compatibility.

The new bounded `0.zip` reference probe completed with:
- 63/63 FMDL files parsed at descriptor/mesh-summary level.
- 79 mesh descriptors and 73,922 summed mesh vertices.
- 5 skeletons scanned for bounded header and printable-string evidence.
- 0 probe errors.
- `archive_role=technical-reference-only; not a PES18 production asset`.
- `production_asset_copy_performed=false`.

This probe does **not** decode FMDL vertex/index payloads, material semantics, SKL parent hierarchies, local transforms, inverse binds, or animation. It does not authorize importing `0.zip` content into production. The archive contains no separately named `.ask`, `.frig`, `.gani`, or `.mtar` members.

## 2. Release ZIP/APK and nested-CPK coverage

The Release ZIP/APK central-directory inventory completed for all 11 ZIP/APK assets:
- all 11 central directories were read successfully;
- 0 scan failures;
- no `dt10` CPK candidates and no database-path candidates.

The nested-CPK scan examined 170 CPK member entries:
- 166 CPK members parsed;
- 2 partial;
- 0 top-level CPK parse failures;
- 2 skipped by the configured 64 MiB per-CPK budget.
- At the inner-CPK level: 168 parsed, 0 partial, 2 failed, 0 skipped.
- Among the 168 parsed directory reports: **0 face-rig or animation sidecar candidates** with extensions `.skl`, `.ask`, `.frig`, `.gani`, `.mtar`, `.mot`, `.anim`, `.anm`, or `.motion`.

Unresolved/limited entries were retained rather than interpreted as negative evidence:

| Release member | Result | Interpretation |
|---|---|---|
| `pes18_elitevippatch_upd2627_callname/dt40_all.cpk` | Skipped; over 64 MiB | Exact standalone `dt40_all.cpk` was already covered by the PHASE387 Release CPK TOC audit. |
| `pes18_elitevippatch_upd2627_callname/dt41_eng_all.cpk` | Skipped; over 64 MiB | Exact standalone `dt41_eng_all.cpk` was already covered by the PHASE387 Release CPK TOC audit. |
| `COACH-MANAGER.MASTERLEAGUE.zip` → `ONFIRE19.cpk` | Failed CPK validation; starts with STFS `CON `, not `CPK ` | Not classified as a CPK; the wrapped payload was not decoded. |
| `ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip` → `SINALIZADOR.cpk` | Failed CPK validation; starts with STFS `CON `, not `CPK ` | Not classified as a CPK; the wrapped payload was not decoded. |

The two `CON ` wrappers belong to separate manager/master-league mod ZIPs. Their failures are not treated as evidence that their inner contents are empty. The 64 MiB skips are covered by the earlier exact-source standalone CPK audit, not silently counted as parsed in this scan.

## 3. Previously completed evidence reused — no rerun

This phase reuses prior verified evidence and does not repeat these large or targeted scans:

- PHASE383: exact `dt32_x36.cpk`–`dt36_x36.cpk` pins and 1,884 `.bin` payload inventory.
- PHASE384: all 1,670 nested `dt36_x36.cpk` face CPK directory TOCs.
- PHASE387: exact standalone CPK TOC inventory for `dt40`–`dt44`, `dt70`, and `dt90`.
- PHASE390: PC `dt13_x64.cpk` file-list lead; this is not X360 evidence.
- PHASE391/396: corrected MINI.PATCH payload evidence and X360 demo-GANI structural parser; those three GANI files are Audi demo yell clips, not player-face animation.
- PHASE392: 983 per-player face CPK directory TOCs from the Release `content.rar` package.
- PHASE394: candidate 40-bone FACE hierarchy and synthetic CPU deformation test; not a recovered animation clip.
- PHASE397: channel-index / track-unit mapping gate and required same-version ASK/FRIG source contract.

The Release manifest still contains no loose `dt13_x36.cpk`. The `content.rar` root scan remains 35/36 parsed; package index 3 (`03-ELITTEE_SOOCCER.cpk`) has an unresolved CPK UTF packet. That unresolved package is retained as **unknown**, not counted as proof that all 36 packages lack animation data. The previously completed 983-child face TOC audit remains valid and is not repeated here.

## 4. Final gate status

| Gate | Status |
|---|---|
| Exact same-version PES18 X360 face-animation source provenance | **BLOCKED** |
| PES18 X360 `face_anim_skel.ask` / `face_render_skel.ask` source decoded | **NOT FOUND** |
| PES18 X360 `face_skel.frig` unit-to-bone map decoded | **NOT FOUND** |
| Player-face PES18 X360 `.gani` clip found and decoded | **NOT FOUND** |
| GANI track units mapped to the exact 40-bone FACE rig | **BLOCKED** |
| Terminal key/frame timing semantics validated | **BLOCKED** |
| Real recovered-clip-driven facial deformation validated | **NOT VALIDATED** |
| Production face GLB / Android runtime asset approved | **NO** |

The legacy `0.zip` `face.skl` must not be used to fill the missing X360 face rig. The synthetic PHASE394 deformation result remains a controlled mathematical test, not evidence of a game-recovered PES18 X360 animation.

## 5. Exact remaining input required

To finish original PES2018 Xbox 360 facial animation recovery, supply or obtain a legally sourced, exact-version PES2018 Xbox 360 game archive, preferably `dt13_x36.cpk`, or another independently proven same-version X360 package exposing all of:

1. `face_anim_skel.ask`
2. `face_render_skel.ask`
3. `face_skel.frig`
4. at least one player-face `.gani` clip (or a documented same-version equivalent).

Before parsing, record original file name/path, platform and version provenance, byte size, SHA-256, CPK header/codec and directory-table integrity. Then decode the ASK/FRIG mapping, validate track units against the exact face bones, resolve timing/key boundaries, and prove one real clip-driven pose on the source face mesh. Do not substitute PC `dt13_x64.cpk`, the legacy `face.skl`, PES2021 assets, or guessed channel-index mappings.

## Workflows and artifact evidence

- Release ZIP + nested CPK diagnostic run: [51759585271](https://github.com/keeyx666/Native-Project/actions/runs/51759585271) — SUCCESS; 0 face-rig/animation path candidates in 168 parsed CPK directories. The full combined rerun [51759993786](https://github.com/keeyx666/Native-Project/actions/runs/51759993786) also completed SUCCESS and repeated the `0.zip` checksum/member probe in the same run.
- Targeted `0.zip` reference verification: [51760216465](https://github.com/keeyx666/Native-Project/actions/runs/51760216465) — SUCCESS; all 5 focused regression tests passed, source hash/CRC verified, 63/63 FMDL descriptor probes and 5 skeleton string probes completed.
- Targeted artifact: `pes18-0zip-face-rig-reference-audit`, ID `17837898898`, SHA-256 `8a3e3f0fa9754f35781d5e4f5322487985cbcec433cfeb4d1663989a967adb86`.
- Native CI run [51759993753](https://github.com/keeyx666/Native-Project/actions/runs/51759993753) on the Release-audit workflow commit completed **SUCCESS**. A later unit-test run [51760216366](https://github.com/keeyx666/Native-Project/actions/runs/51760216366) hit Maven Central HTTP 429 while resolving `bcprov-jdk18on:1.80` before tests executed; its retry was cancelled by a subsequent branch push. This transient dependency-download failure is not counted as a test pass or a code regression. The latest documentation-only head is separately covered by queued Native run [51760542899](https://github.com/keeyx666/Native-Project/actions/runs/51760542899).

## Change boundary

This phase changes documentation and bounded audit workflows only. It does not change the FACE candidate rig, model/skin payloads, production GLB, Android assets, APK payload, player/roster identity, or XSave content. `main` remains untouched.
