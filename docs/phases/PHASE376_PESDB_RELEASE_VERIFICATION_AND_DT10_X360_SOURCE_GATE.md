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
- Verified `dt10_x36.cpk` source and DT10 payload extraction/schema validation: **blocked on obtaining the actual X360 source file**.

## Superseding source update — 25 December 2026 (KeeyX-Claude)

The source-search result above is historical as of 24 December. The live Release was updated on 25 December and now includes direct dt00_x36.cpk, dt10_x36.cpk, dt11_x36.cpk, dt12_x36.cpk, dt13_x36.cpk, dt15_x36.cpk, dt16_x36.cpk, dt17_x36.cpk, dt18_x36.cpk, dt19_x36.cpk, dt20_bra_x36.cpk, dt20_use_x36.cpk, and dt30_x36.cpk assets. These are additional to the previously catalogued direct DT CPKs. The live Release now has **27 direct dt*.cpk assets**. This addendum supersedes the earlier statement that the DT10 source was unavailable.

### Direct DT Release TOC inventory

- Workflow: [PES18 direct DT CPK inventory (new), run 51778505521](https://github.com/keeyx666/Native-Project/actions/runs/51778505521) — **SUCCESS**.
- All 13 newly uploaded direct DT CPK files matched the live Release size and SHA-256 metadata.
- All 13 CPK directory TOCs passed the strict schema gate: 13 parsed, 0 partial, 0 rejected.
- The 13-file inventory found ten exact common/etc/pesdb/*.bin paths in DT10, and 5,248 path candidates across the selected new sources for animation/skeleton discovery. Candidate file names are discovery evidence, not payload validation.
- DT13's parsed TOC includes 372 animation/skeleton path candidates, including AnimeTable, body .mtar, face .gani, .ask, and .frig entries. No animation clip or rig has been semantically or runtime validated by the TOC scan alone.
- The direct-DT inventory workflow never downloads or scans content.rar, ZIP patch archives, STFS containers, or game APKs.

### DT10 direct database payload audit

- Workflow: [PES18 DT10 database payload and record-alignment audit, run 51779430506](https://github.com/keeyx666/Native-Project/actions/runs/51779430506) — **SUCCESS**.
- Source: dt10_x36.cpk, 1,105,920 bytes, SHA-256 c28ff1ca2f850205c36bb1655c94a687afeb5e96e5402ae122b0ce58cc6e965c.
- The CPK directory has a validated CpkTocInfo schema with 136 entries. Ten exact database entries under common/etc/pesdb/ were read using bounded CPK ranges and decoded through the WESYS wrapper. Stored and decoded SHA-256 values are recorded in CI artifact pes18-dt10-pesdb-payload-audit (artifact ID 17846456601). The artifact contains metadata only; extracted game-data binaries are not uploaded.
- The ten extracted paths are Coach.bin, Competition.bin, CompetitionEntry.bin, CompetitionRegulation.bin, Player.bin, PlayerAssignment.bin, Stadium.bin, Tactics.bin, TacticsFormation.bin, and Team.bin.
- The core identity records are consistent as X360 big-endian at prefix offset zero:
  - Player.bin: 12,354 records x 192 bytes; 12,354 unique IDs, ID range 745–378,578; no duplicate IDs, missing names, or UTF-8 replacement records.
  - Team.bin: 476 records x 1,400 bytes; 476 unique IDs, ID range 1–5,189; no duplicate IDs, missing names, or UTF-8 replacement records.
  - PlayerAssignment.bin: 12,869 records x 16 bytes; 12,218 unique players, 474 unique teams, 12,869 unique player/team links, zero duplicate links, zero zero-valued identity words, and zero missing player/team references.
- The first three 32-bit assignment words are checked as big-endian entry/player/team identity fields. The fourth word remains opaque and is not interpreted. This audit validates the identity links and the tested record boundaries; it does not validate every player attribute field, coach/competition/tactics table schema, or complete game semantics.
- No prefix bytes were stripped, no record rows were edited, no player attributes were promoted, and no DT10 data was imported into an active career save.

### Selective integration from KeeyX-PES-New

The branch is substantially diverged from KeeyX-Claude, so no blind full-branch merge was performed. The following direct-DT research tools, focused tests, and direct-source workflow were selectively integrated into KeeyX-Claude: model census/struct-array probes, player-suit/face-hair/boots diagnostics, animation-skeleton inventory, material diagnostics, DT36 crosswalk/prefix/structural probes, and DT90 animation debug reference audit. The model-census workflow was adapted to trigger on KeeyX-Claude. No content.rar workflow or seven-part RAR source path was integrated.

### Remaining source gates

1. Schema-validate the remaining seven DT10 tables (Coach, Competition, CompetitionEntry, CompetitionRegulation, Stadium, Tactics, and TacticsFormation) independently before using them.
2. Validate player attribute offsets/semantics against a trusted X360 schema or independently corroborated source; do not infer attributes from numeric proximity or the eFootball PESDB crosswalk.
3. Decode bounded DT13 animation/skeleton payloads and validate their structure, track mapping, and matching rig before claiming animation support.
4. Keep the source-only identity audit separate from KeeyX career import until a versioned, tested conversion contract exists.