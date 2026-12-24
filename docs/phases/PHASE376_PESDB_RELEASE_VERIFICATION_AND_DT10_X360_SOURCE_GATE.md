# Phase 376 — PESDB Release Verification and PES18 X360 DT10 Source Gate

Date: 2026-12-24
Branch: `KeeyX-Update`
Base HEAD before this documentation commit: `44ca4b2712968eb2dfae7fce42500d79e92c60e0`

## Scope

This phase records independent verification of the PESDB Release Data Pack 0.3.0 and the remaining source gate for the PES 2018 Xbox 360 DT10 database. It does not change UI, navigation, Music Player, player records, or the current X360 parsers.

## PESDB Release Data Pack 0.3.0 — independently verified

- Source mapping commit: `ef70f9fe7dca44fde75c3755b17d61f38bc5eefd`.
- GitHub Actions workflow: [PESDB Release Data Pack run #4](https://github.com/keeyx666/Native-Project/actions/runs/51522816758) — SUCCESS.
- Job `validate-build-publish` — SUCCESS. The validator tests, verified-row gate, release ZIP build, artifact upload, duplicate-tag check, and GitHub Release publication all completed successfully.
- Native unit workflow run #2376 (run ID `51522816794`) — SUCCESS, including JVM tests, PESDB release-pack tooling tests, and debug APK compilation.
- Published stable release: [pesdb-data-v0.3.0](https://github.com/keeyx666/Native-Project/releases/tag/pesdb-data-v0.3.0).
- GitHub Release asset `KeeyX-PESDB-Release-Data-Pack.zip`: 2,248 bytes; SHA-256 `d54e6f2cfa9e3fa6e02c82592a9758fb03dcc4eceb4fe170a3cb4c1102b4ea9c`.
- CI artifact `KeeyX-PESDB-Data-Pack-0.3.0` (ID `17742074083`) was downloaded and inspected. Its inner Release ZIP SHA-256 exactly matches the GitHub Release asset digest above.
- Inner manifest and mapping checks passed: schema 1, version 0.3.0, 30 rows, 30 unique internal `game_player_id + game_player_serial` pairs, 30 unique PESDB card IDs, all rows marked `verified`, and `mappings.json` SHA-256 matches the manifest (`4ab4cc935fd24eba5c14fda792b4eff3234cd2183cd37c84456703352c901c3b`). The release has zero photos; this is valid for the current mapping-only pack.

## Android release synchronization path — code and CI verified

The existing code path is connected:

1. `GameScreens.startLatestPesdbPack()` calls `PesdbReleaseCatalog.fetchLatest()`.
2. The catalog selects the newest stable semantic version and accepts only the exact HTTPS asset path for `keeyx666/Native-Project`, the selected release tag, and `KeeyX-PESDB-Release-Data-Pack.zip`.
3. `DataPackManager.install()` requires a ZIP for `Pack.PESDB` and calls `PesdbReleasePackIndex.validateArchive()` before extraction.
4. The pack index validates manifest schema/version/count, mapping checksum, verified status, PESDB source URLs, unique internal/provider identities, safe archive paths, and any declared photo checksums and image signatures.
5. The installed mapping is stored under the app-private `pesdb` folder. `findProviderCard(game_player_id, serial)` resolves a card ID only for an exact internal ID + serial pair; `PlayerPhotoView` consumes that resolved provider ID.

The release catalog/index tests and the PESDB tooling tests passed in the recorded CI runs. No physical-device download/install/refresh smoke test is claimed by this phase.

## Strict identity boundary

The 30-row PESDB dataset was curated and cross-checked against the eFootball V9-era `squad_registry.json` and `player_names.tsv`. It is a separate provider-identity crosswalk. It must not be treated as a source of PES18 X360 player IDs, team IDs, assignments, or attributes. Do not merge or infer X360 IDs from PESDB card IDs, player names, record order, or numeric proximity.

`KxPesdbSync` is the older user-supplied PESDB list/profile import path. It is separate from the versioned GitHub Release Data Pack synchronization path above.

## PES18 X360 DT10 source search — current result

- All five GitHub Releases currently listed for this repository were inspected. None has a standalone asset named `dt10_x36.cpk`, `default.xex`, `Player.bin`, `PlayerAssignment.bin`, or `Team.bin`.
- The pinned `leeyx-body-v11` release contains standalone CPK assets such as `dt32_x36.cpk`, `dt33_x36.cpk`, `dt34_x36.cpk`, `dt35_x36.cpk`, `dt36_x36.cpk`, `dt40_all.cpk`, `dt41_eng_all.cpk`, `dt42_x36.cpk`, `dt43_eng_x36.cpk`, `dt44_all.cpk`, `dt70_x36.cpk`, and `dt90_x36.cpk`; it does not list `dt10_x36.cpk`.
- The previously recorded 12/12 standalone-CPK path inventory found only `PlayerAppearance.bin` and `RefereeAppearance.bin`, both in `dt36_x36.cpk`. It did not find the DT10 player/team database tables.
- The separate 36-inner-CPK `content.rar` audit remains incomplete: 19 TOCs fully parsed with zero known database-path candidates; 16 partial and one failed. Partial/failed TOCs remain unknown, not proof of absence.
- Other large patch/container assets in the release have not all had their nested contents fully audited. Therefore the conclusion is limited to the verified asset sets above; it is not a claim that no copy exists anywhere.

A legitimate source reference for PES18 Xbox 360 Europe states that the complete game input is the user's own disc dump (`default.xex` plus the 36 CPKs and `nxeart`), and that game data is not committed to that project: [PES2018 X360 source requirements](https://github.com/sharifhidayatulloh/pes2018-recomp/blob/pes2018/docs/PES2018.md).

## Additional nested STFS PESDB extraction — validated, but not DT10 provenance

A separate extraction audit completed after this phase's initial source inventory:

- Workflow: [PES18 X360 Database Payload Extraction run 51604020952](https://github.com/keeyx666/Native-Project/actions/runs/51604020952) — SUCCESS.
- Source chain: Release `leeyx-body-v11` → seven verified `content.rar` volumes → STFS package member `content/0000000000000000/4A3007D3/00000001/35-ELITTEE_SOOCCER.cpk`.
- Inner CPK SHA-256: `b6b2d43597356c0a9d15bbaaa57b2a2364d859206f147db2bcdccd69cab4841b`.
- The CPK inventory contained 136 PESDB `.bin` candidates: 44 non-empty entries passed bounded offset, WESYS size/decompression, and source-specific TOC CRC validation; 92 were zero-byte placeholders.
- `Player.Bin`, `PlayerAssignment.bin`, and `Team.bin` passed independent schema and referential validation: 18,561 Player records, 15,262 assignment rows, and 567 Team records. All assignment references resolve. Console DWORD identity fields are read big-endian; duplicate Player IDs are reported and preserved.
- The metadata-only evidence is documented in [PES18 X360 database extraction](../../pesdb/PES18_X360_DATABASE_EXTRACTION.md). No raw game binaries were added to the repository or production assets.

**Source boundary:** this proves the contents of the nested `35-ELITTEE_SOOCCER.cpk` inside that STFS package. It does not prove that the package is the official PES 2018 Xbox 360 Europe disc dump or that this CPK is the standalone `dt10_x36.cpk`. Therefore this extraction does not satisfy the strict DT10 source gate above. Do not relabel these records as official DT10 data, infer missing DT10 tables from this package, or publish them as the canonical X360 database pack until a verified user-owned original source is obtained and hashed.

## Existing X360 work remains separate from DT10

The following are validated EDIT-save exports, not a replacement for DT10:

- Phase 372: X360 EDIT player identity, Team identity, and 32-slot roster assignment export.
- Phase 373: EDIT-save Game Plan/tactics section.
- Phase 374: X360 EDIT player abilities, positions, skills, weak-foot and appearance fields.
- Phase 375: EDIT-save manager, competition, stadium, and opaque-section inventory.

The X360 EDIT source and its parsers do not establish the contents or schema of DT10 `Player.bin`, `PlayerAssignment.bin`, `Team.bin`, `Coach.bin`, `Tactics.bin`, or `TacticsFormation.bin`.

## Next source gate

Before decoding or publishing a PES18 X360 database pack:

1. Obtain `dt10_x36.cpk` from a verified, user-owned PES 2018 Xbox 360 Europe disc/dump (or the exact source folder from that same dump).
2. Record source filename, byte length, and SHA-256 before parsing.
3. Validate the CPK header, TOC table schema, file offsets, stored sizes, expanded sizes, and archive bounds. Preserve exact internal paths and do not infer paths from PC/PS3 layouts.
4. Locate the actual database entries from that validated TOC. Extract only bounded, exact entries; compressed payloads require a verified decoder and size checks before use.
5. Schema-validate each raw table independently, beginning with `Player.bin`, `PlayerAssignment.bin`, and `Team.bin`; then inspect the coach, competition, country, and tactics tables where present.
6. Cross-check decoded IDs, team links, and player counts against the X360 EDIT exports as corroboration only. Keep unmatched records explicit. Do not promote the PESDB/eFootball card crosswalk to X360 identity evidence.
7. Only after these gates pass, prepare a versioned X360 database Data Pack and add its own independent validation and synchronization contract.

## Status

- PESDB → validation → Data Pack 0.3.0 → GitHub Release publication: **complete and CI-verified**.
- Android Release discovery, ZIP validation, private installation path, and exact ID+serial lookup: **implemented and unit/tooling-tested**; physical-device end-to-end smoke test remains outstanding.
- PES18 X360 EDIT identity/team/roster and EDIT player-detail parsing: **separate existing work; do not conflate with DT10**.
- Nested STFS `35-ELITTEE_SOOCCER.cpk` extraction and three-core-table schema validation: **complete for that package only**. Verified standalone `dt10_x36.cpk` provenance and official DT10 payload extraction/schema validation: **still blocked on obtaining the actual X360 source file**.
