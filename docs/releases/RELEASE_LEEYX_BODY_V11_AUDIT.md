# Release v11 Asset Audit — 2026-12-19

Release: [KeeyX Body v11](https://github.com/keeyx666/Native-Project/releases/tag/leeyx-body-v11)  
Tag: `leeyx-body-v11`  
Release ID: `485789362`  
Assets listed by GitHub: **22**  
Total uploaded bytes: **7,742,920,860** (about **7.21 GiB**).

## Important scope limitation

This audit verifies the complete GitHub release asset inventory, file names, byte sizes, content types, and SHA-256 digests from release metadata. It does **not** claim that the binary payloads inside ZIP/CPK files were extracted or inspected. The GitHub connector used here returns text/metadata and does not download release binary assets. No archive contents, model hierarchy, textures, or patch internals are verified by this report.

## Inventory

| Asset | Size (MiB) | Type | Initial classification |
|---|---:|---|---|
| COACH-MANAGER.MASTERLEAGUE.zip | 226.5 | ZIP | ML presentation/coach assets; inspect archive before conversion |
| dt32_x36.cpk | 255.2 | CPK | Game data; not directly loadable by Android app |
| dt33_x36.cpk | 41.3 | CPK | Game data; not directly loadable by Android app |
| dt34_x36.cpk | 201.2 | CPK | Game data; not directly loadable by Android app |
| dt35_x36.cpk | 96.4 | CPK | Game data; not directly loadable by Android app |
| dt36_x36.cpk | 1641.2 | CPK | Very large game data; do not bundle in APK |
| dt40_all.cpk | 149.5 | CPK | Game data; not directly loadable by Android app |
| dt41_bra_all.cpk | 409.2 | CPK | Game data; not directly loadable by Android app |
| dt41_eng_all.cpk | 538.4 | CPK | Game data; not directly loadable by Android app |
| dt42_x36.cpk | 0.1 | CPK | Game data; inspect header/contents |
| dt43_bra_x36.cpk | 0.2 | CPK | Game data; inspect header/contents |
| dt43_eng_x36.cpk | 0.3 | CPK | Game data; inspect header/contents |
| dt44_all.cpk | 841.0 | CPK | Game data; not directly loadable by Android app |
| dt70_x36.cpk | 397.1 | CPK | Game data; not directly loadable by Android app |
| dt90_x36.cpk | 1.7 | CPK | Game data; inspect header/contents |
| MINI.PATCH.PES18.V1.zip | 1978.9 | ZIP | Large patch bundle; inspect manifest and compatibility before use |
| New.Body.Global.Model.v11.zip | 59.6 | ZIP | Highest-priority model candidate; inspect formats, rig, textures, and license/redistribution scope |
| nxeart | 0.7 | Binary | Unknown format; identify magic/header before use |
| PATCH.TURF_PITCH_RUMPUT.zip | 332.8 | ZIP | Pitch/turf visual candidate; convert only selected assets to Android-friendly formats |
| ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip | 59.7 | ZIP | ML press-room visual candidate; inspect archive before conversion |
| SCOREBOARD.PES2018.PORT.zip | 145.3 | ZIP | Scoreboard visual candidate; inspect archive before conversion |
| su2008d200_00000000 | 8.0 | Binary | Unknown format; identify magic/header before use |

## KeeyX integration status

- Existing KeeyX code already declares Filament 1.56.0 and includes a native GLB viewer smoke-test path.
- The bundled `preflight_arm_reference.glb` is a test component, not a complete footballer.
- The current player registry intentionally refuses to assign an unverified individual GLB to a player.
- No release asset has been copied into the APK or assigned to a player in this audit.
- No CPK/ZIP has been embedded as raw APK assets. This avoids adding multi-gigabyte payloads, startup I/O, and memory pressure to the Android app.

## Integration order after binary access

1. Inspect `New.Body.Global.Model.v11.zip` first. Identify formats and whether it contains a complete, rigged model or only static parts.
2. Inspect `COACH-MANAGER.MASTERLEAGUE.zip` and `ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip` for standalone images/models suitable for native UI scenes.
3. Inspect `SCOREBOARD.PES2018.PORT.zip` and `PATCH.TURF_PITCH_RUMPUT.zip`; convert only selected visual assets to optimized Android formats.
4. Treat the 2 GB patch ZIP and all CPKs as source/game archives, not app-ready resources. Extract only specific, authorized assets needed by KeeyX, after confirming format and compatibility.
5. Convert valid model candidates to GLB with textures/materials and skeleton/skin intact. Validate one model in Filament before linking it to a player.
6. Keep all heavy optional assets outside the initial APK where practical; use a versioned on-demand asset pack with size limits, integrity checks, and caching.
7. Preserve internal player IDs, PESDB card IDs, and `.Xsave` compatibility. Do not modify save payloads to store model binaries.

## Release SHA-256 digests

```text
COACH-MANAGER.MASTERLEAGUE.zip  ac97cc961bef71db2f12835555c2e25b482d53a815e26ff9d82a2d3ae9e49398
dt32_x36.cpk                    4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b
dt33_x36.cpk                    9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032
dt34_x36.cpk                    bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4
dt35_x36.cpk                    39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51
dt36_x36.cpk                    182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347
dt40_all.cpk                    d47885e08f2f356f3397722fa2804fb5694d93975369afc936ba63b5fed61f7b
dt41_bra_all.cpk                50f8a1f40e4481bd6c873f4c7dbd0a377569ad01b90ca19394bbcf3a29e570c7
dt41_eng_all.cpk                fb5acc5f17c96b8b23ce0215cbc1ecf62750c4ee7b0c95b1a4c74876aa7b44cb
dt42_x36.cpk                    caf501f13f72f86cec5be8a56abb70ad5912a5c287b156e8d2cb80bec86a2807
dt43_bra_x36.cpk                a69a372cd67a830bceb569f1b6c7e43ffc98fdec8846071c675ea06ad2e24121
dt43_eng_x36.cpk                bfdef6cb5b1bad2bfff78fe3fd348d92e0300daa839ba7da3495442078671629
dt44_all.cpk                    e4ef242f511dab103804ed4e2e62ff464840b8ba402a7e043e748568a6f5e87e
dt70_x36.cpk                    6bc70f45d0f3bad14b5b67c86eb5de917ccabbb7e95843944da0da4e62daa095
dt90_x36.cpk                    2900002264f39493102116593be050b882a8099c588d661dee216963ab39b786
MINI.PATCH.PES18.V1.zip         992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d
New.Body.Global.Model.v11.zip   177d7350c27326b4b0f42c0d35ed165babb029cc16d6824985c3ed63fb6ca84a
nxeart                          964ace6be4f0ffb757a25f4a0c957fbb138027a8b19ae471f45831ad53c20b7f
PATCH.TURF_PITCH_RUMPUT.zip     2f915196c03339f6304bf4308383c95e53e6cc9213ddd3456d6593e72097f720
ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip e0c3d27f6583246f2209e8bde257263d751b7a2fb05fa82d3df63c2852268ed7
SCOREBOARD.PES2018.PORT.zip     e6f7c562af6bd147a57072b38860b7fd5cbbc5eebf85f7f063e35b0c83593d19
su2008d200_00000000             bf678be98ecddee752748927c59d0d86f72d920ff48efc88b2e5eaf8d9d7c8dd
```
