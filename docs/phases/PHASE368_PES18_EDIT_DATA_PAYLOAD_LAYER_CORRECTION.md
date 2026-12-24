# PHASE368 — PES18 EDIT Data-Bin Layer Correction and Callname ZIP Player Audit

Date: 2026-12-24  
Branch: `KeeyX-Update`  
Source release: [`leeyx-body-v11`](https://github.com/keeyx666/Native-Project/releases/tag/leeyx-body-v11)

## Purpose

Continue the PES 2018 2026/27 roster audit without rebuilding work already present in older branches or legacy. The existing pipeline validated the STFS save wrapper and extracted its inner `data.bin`, but it then passed that inner data block to the full-file PESX decryptor. That conflates two different format layers.

## Changes in this phase

- Add a bounded parser that first tries the known raw PES18 EDIT data-block layout and falls back to a complete encrypted PESX file only when direct parsing rejects the bytes.
- Keep both diagnostics when neither representation validates; never emit player rows from a failed parse.
- Apply the same logic to the STFS save audit.
- Add a dedicated audit for `SAVE DATA/EDIT00000000/data.bin` inside `pes18_elitevippatch_upd2627_callname.1.zip`, including its SHA-256 and a CSV/JSON player-table export only after validation.
- Preserve commentary-name IDs as a separate identifier space. No automatic join to `R######` audio tokens or eFootball/PESDB card IDs is made by this phase.

## Reuse and branch/legacy cross-check

- `KeeyX-AllRank-Standalone` and `integration/phase352-keeyx-online-music-foundation` contain the older PESDB importer foundation, but not the current Release Data Pack pipeline or this PES18 EDIT/CPK audit tooling.
- `baseline/legacy-hybrid/index.html` contains the historical PESDB page parser/import flow for attributes, positions, skills, height, weight, nationality and foot. It is an eFootball/PESDB profile importer, not a PES18 EDIT save parser.
- Current `squad_registry.json` is sourced from the eFootball V9 save, not the PES18 2026/27 patch. It must not be treated as the PES18 master roster.
- PESDB Data Pack 0.3.0 remains a separate 30-row mapping package keyed by eFootball player ID and serial. It is not the PES18 roster export.

## Evidence boundaries

- The Release audit verified the RAR reconstruction hash, all 36 outer CPK/STFS packages, and an exact one-to-one filename join between 36 active DpFileList entries and 36 packages. This does not mean every inner CPK directory or payload was semantically parsed.
- The previous STFS save audit returned `pesx_rejected`: STFS block hashes passed, but player rows were not parsed. A successful workflow job was not evidence of a successful player-table export.
- The callname ZIP's `data.bin` and the RAR save's `data.bin` have equal sizes but different SHA-256 values. They are separate source snapshots and must be audited independently.
- The EditPlayerName banks and 4,653 `R######` candidates are useful name/audio evidence only. Their linkage to EDIT commentary IDs and player IDs remains unproven.

## Validation

The automated tests cover direct raw EDIT data, a full PESX fallback fixture, rejection diagnostics, and extraction of the exact callname ZIP member. The release workflow must still run against the actual GitHub Release files to establish whether either real `data.bin` parses.

## Status

Implementation is complete only after the branch CI run confirms the new tests and produces actual source-audit reports. A `payload_rejected` result remains a valid diagnostic outcome, not a parsed roster. No full PES18 database or complete stats/transfer update is claimed by this phase.

## Actual callname ZIP source result (2026-12-24)

Targeted audit run [51525377238](https://github.com/keeyx666/Native-Project/actions/runs/51525377238) completed successfully, and all five format tests passed. The real source member was extracted and hashed, but its player table did **not** pass either currently supported interpretation:

- Member: `pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin`
- Size: `5,203,344` bytes
- SHA-256: `be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078`
- The initial generic/PC EDIT parser interpreted the count as little-endian (`29,515`) and the full PESX parser rejected the data-block as an outer PESX wrapper. That first attempt did not export rows.
- Phase 369 supersedes that initial result with a dedicated X360 table profile: it reads the X360 count words as big-endian and validates a bounded 19,315-record identity table. The numeric player-ID byte order and all player attributes remain separately unresolved.

The initial rejection was a format-profile mismatch, not proof that the patch contains no player data. The generic parser's safety limits remain unchanged; X360 support lives in a separate parser with its own geometry checks.

## Additional CPK mapper cross-check

The older `feature/pes18-cpk-toc-mapper` branch already contained a basic CPK header/TOC mapper. The current `KeeyX-Update` version is more advanced: it parses CRI UTF tables, extracts a bounded `PlayerAppearance.bin` index when available, and inspects selected nested face CPKs. Its appearance index provides 32-bit player references from fixed 60-byte records; it does not provide player names, ratings, positions, abilities, or transfer data by itself. The branch work was therefore reused as an ID/appearance evidence path, not treated as a complete roster source.

The full RAR audit also needs to be read conservatively: 36/36 outer STFS CPK packages matched the active DpFileList filenames, while only 19 inner CPK directory inventories parsed, 16 were partial, and 1 failed. That is not a full semantic extraction of all player database files.
