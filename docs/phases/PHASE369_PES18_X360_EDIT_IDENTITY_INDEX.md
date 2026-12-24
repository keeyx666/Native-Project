# PHASE369 — PES18 X360 EDIT Identity Index and PlayerAppearance ID Cross-Check

Date: 2026-12-24  
Branch: `KeeyX-Update`  
Source release: [`leeyx-body-v11`](https://github.com/keeyx666/Native-Project/releases/tag/leeyx-body-v11)  
Primary source archive: `pes18_elitevippatch_upd2627_callname.1.zip`

## Reuse found in branch and legacy history

- `feature/pes18-cpk-toc-mapper` contained an older CPK header/TOC mapper. The implementation in `KeeyX-Update` is more complete and has a bounded `PlayerAppearance.bin` extraction path; this phase reuses it instead of creating a second CPK format reader.
- `KeeyX-AllRank-Standalone` and `integration/phase352-keeyx-online-music-foundation` had the earlier PESDB web-profile importer, but no equivalent PES18 X360 EDIT identity parser or the current Data Pack Release pipeline.
- `baseline/legacy-hybrid/index.html` imports PESDB/eFootball profile attributes (height, weight, nationality, foot, positions, playing style, skills and ratings). It is not a PES18 EDIT parser.
- Current `squad_registry.json` and `player_names.tsv` are eFootball V9-era inputs. They remain a separate reference source; their IDs are not silently reused as PES18 IDs.

## Source snapshot and byte integrity

- ZIP member: `pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin`
- Size: 5,203,344 bytes
- SHA-256: `be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078`
- The ZIP member is separately hashed from `content.rar`'s STFS-contained save data. The two same-size payloads have different hashes and are not treated as the same snapshot.

## X360 identity-table structural result

A separate X360 profile parser was added. It does not relax the generic PC EDIT parser's limits or auto-detect endianness based only on plausibility.

- Header size: `0x7C`
- X360 player count: `19,315` at offset `0x60`, read as a big-endian 16-bit word
- X360 team count: `599` at offset `0x64`, read as a big-endian 16-bit word
- Player table start: `0x7C`
- Player record traversal stride: `0xBC`, corroborated by the PES18 `4ccEditor` `extract_player_entry18` loop
- Known team-table boundary: `0x3C3E5C`
- Reserved capacity before the team table: `21,000` records
- Parsed table end for 19,315 rows: `0x3768F0`

The raw source yields 19,312 non-empty player-name fields and 19,306 non-empty shirt-name fields. It has no invalid UTF-8 name fields under this layout. A total of 19,191 records have a non-zero appearance-reference field; all 19,191 of those references reproduce the player-ID field's same four raw bytes. The remaining 124 appearance-reference fields are zero.

Both numeric interpretations of the four ID bytes are unique. The big-endian candidates are strictly increasing in record order, while little-endian candidates are not. This is evidence for big-endian ordering, but the parser deliberately does not select a byte order from ordering alone.

The verified `dt36_x36.cpk` `PlayerAppearance.bin` comparison was run against the Release asset after exact size/SHA-256 verification. The index contains 13,290 unique, nonzero IDs in 60-byte records. Cross-check result:

- Big-endian EDIT candidates: 12,026/13,290 appearance IDs overlap (90.4891% appearance-index coverage); 12,026/19,315 roster IDs overlap (62.2625% roster coverage); 1,264 appearance IDs absent from the EDIT candidate set; 7,289 EDIT candidates absent from this appearance index.
- Little-endian EDIT candidates: zero overlap with the 13,290 appearance IDs.
- The configured confirmation thresholds require at least 95% appearance coverage and 90% roster coverage, with a strong separation from the alternate candidate. Big-endian passes the separation signal but fails both coverage thresholds, so the result remains **inconclusive**. No byte order is selected in the Data Pack or parser output.



### Cross-check distribution shape (computed from the exported CSVs)

The non-matches are not evenly distributed across the roster:

- The BE candidate sequence is strictly increasing across all 19,315 EDIT records; the PlayerAppearance index is also strictly increasing across its 13,290 records.
- Of the 7,289 roster IDs absent from the current appearance index, two large contiguous record-index runs account for 4,671: EDIT records 574–3,939 (3,366 IDs, values 16,836–20,381) and records 16,894–18,198 (1,305 IDs, values 117,562–122,017). The remaining 2,618 misses occur in smaller runs, including parts of the high 0x40000000-range ID region.
- Of the 1,264 appearance IDs absent from the roster, the largest contiguous appearance-index run is records 12,012–12,219 (208 IDs, values 369,441–376,971); the other misses are fragmented across 173 additional runs.

These clusters are evidence that the two lists may represent different roster slices, different data snapshots, or different inclusion rules. They do not prove which explanation is correct, and they do not justify inferring player identities from ID proximity or record order.

A coarse 1,000-record bucket count confirms the discontinuity (bucket is the X360 EDIT `record_index`; the final bucket contains 315 records):

| EDIT record-index range | IDs also present in dt36 PlayerAppearance |
|---|---:|
| 0–999 | 429 |
| 1,000–1,999 | 0 |
| 2,000–2,999 | 0 |
| 3,000–3,999 | 44 |
| 4,000–4,999 | 863 |
| 5,000–5,999 | 832 |
| 6,000–6,999 | 800 |
| 7,000–7,999 | 987 |
| 8,000–8,999 | 944 |
| 9,000–9,999 | 857 |
| 10,000–10,999 | 785 |
| 11,000–11,999 | 831 |
| 12,000–12,999 | 709 |
| 13,000–13,999 | 746 |
| 14,000–14,999 | 739 |
| 15,000–15,999 | 871 |
| 16,000–16,999 | 671 |
| 17,000–17,999 | 0 |
| 18,000–18,999 | 608 |
| 19,000–19,314 | 310 |

The bucket counts sum to the same 12,026 exact ID overlaps. This is a diagnostic of set coverage only; it does not assign a club, league, or semantic role to any record-index band.

The limited overlap may reflect different database snapshots, an incomplete appearance index for this roster, or another ID-space distinction; this comparison alone cannot distinguish those causes. Do not force-match the remaining 7,289 EDIT candidates or claim all 19,315 IDs are appearance-resolved.

## Statistics and roster limits

- This phase exports identity fields only: raw ID bytes, both numeric ID candidates, player name, shirt name, and raw appearance-reference bytes.
- The parser's ID endian status stays unresolved even though the big-endian candidate matches the verified appearance index much better than little-endian.
- Attributes, positions, skills, overall rating, team assignments, transfers, and commentary-name linkage are **not** decoded or claimed.
- No record is mapped to a PESDB/eFootball card ID.
- The 4,653 callname R-token candidates remain audio/name evidence only; their association with player IDs is not established here.

## Automation and validation

The targeted release-audit workflow now:
1. Parses the X360 identity table after ZIP extraction.
2. Downloads `dt36_x36.cpk` from the same pinned Release and verifies its size and SHA-256 against the Release manifest.
3. Uses the existing CPK mapper to locate/extract `PlayerAppearance.bin` when present; the extracted index is validated for 60-byte geometry, unique/nonzero IDs, and raw source bounds.
4. Compares both EDIT ID-endianness candidates with that index. The current verified `dt36` comparison is inconclusive (BE overlap 12,026; LE overlap 0) because coverage is below the pre-set confirmation thresholds.
5. Uploads the CSV and JSON audit reports as a workflow artifact.

A separate CPK-batch inventory improvement now retains full TOC directory entries and extracts database-path candidates from the entire TOC, rather than relying on the first 500 sample paths. Known candidate names include `Player.bin`, `Team.bin`, `PlayerAssignment.bin`, `Coach.bin`, and selected competition/tactics files. Path discovery is not the same as decoding those data files.

Unit tests cover valid X360 table geometry, the appearance-reference raw-byte relation, invalid UTF-8, duplicate IDs, reserved-capacity rejection, and strong-versus-weak ID cross-check results.

## Status

Identity-field indexing is structurally validated, but numeric ID byte order remains inconclusive against the current dt36 appearance index. The complete 36-CPK batch audit is being extended to expose all database-path candidates; those tables must still be extracted and schema-validated before any statistics or team data can be imported. This is not yet a complete or production-ready PES18 database pack. Data Pack 0.3.0 remains the separate 30-row PESDB/eFootball mapping release.


## CI verification and artifact evidence — 2026-12-24

The latest targeted audit completed successfully on branch `KeeyX-Update`:

- Workflow run: [51533296744](https://github.com/keeyx666/Native-Project/actions/runs/51533296744)
- Tested code commit: `8d26c451aee359d9595ea96a1b1f413e290c9eb2`
- Artifact: `pes2018-targeted-patch-assets-audit` (8,448,418 bytes; SHA-256 `c24c14837dcd0d92aab3c84d2d8e7d4a2ea1d6cdf80204a5ea7df3d5dfc87408`)
- The workflow test step, source inventory, X360 identity index, dt36 CPK map, ID cross-check, and report upload all completed successfully.
- `dt36_x36.cpk` source verification passed: 1,720,875,070 bytes; SHA-256 `182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347`.
- The CPK TOC contains 1,674 entries. In this particular dt36 archive, all listed entries have equal `FileSize` and `ExtractSize`; therefore the compressed-payload guard is validated by its dedicated regression fixture, not by a compressed entry in dt36.
- The exported CSVs independently reproduce 19,315 X360 roster records and 13,290 appearance records. The BE overlap remains 12,026 (90.4891% appearance coverage; 62.2625% roster coverage), and LE overlap remains zero. The report remains `inconclusive`; `id_endianness_selected` is null.

The preceding CI failure at run `51532382375` was isolated to an incorrectly assembled CRI UTF unit-test fixture; the test was corrected to honor the byte-8-relative UTF body offsets. Three additional tests now cover the stored-size/expanded-size gate, the allowed bounded raw read, and bounds/short-read rejection. The next data-decoding phase remains blocked on resolving the identity/reference coverage gap; no attributes, team assignments, or transfers are validated by this run.


## Independent EDIT record-layout corroboration

The community reference [Pro Evolution Soccer 2018 — Edit file (Rigged Wiki)](https://implyingrigged.info/wiki/Pro_Evolution_Soccer_2018/Edit_file) documents the two adjacent subrecords separately:

- Player data entry: `0x74` bytes, beginning at `0x7C`; its documented ID is at relative offset `0x00`, player name at `0x34` for 46 bytes, and print name at `0x62` for 18 bytes.
- Player appearance entry: `0x48` bytes, immediately following the player data entry; its first four bytes at relative offset `0x00` are a player reference.
- Combined per-player stride: `0x74 + 0x48 = 0xBC` bytes.

This independently corroborates the current X360 parser's `PLAYER_RECORD_SIZE=0xBC`, `PLAYER_NAME_OFFSET=0x34`, `SHIRT_NAME_OFFSET=0x62`, and `APPEARANCE_ID_OFFSET=0x74`. It also explains the reserved 21,000-slot region exactly: `0x3C3E5C - 0x7C = 21,000 × 0xBC` bytes. The source labels its documentation as work-in-progress, so this is structural corroboration—not proof that all X360 attribute bitfields have the same semantics or that every release snapshot matches.

The reference does not settle the numeric byte order. Its 4-byte ID fields and their semantics must still be checked against raw source data and independent IDs. The current dt36 set-overlap thresholds remain unmet, so endianness remains unresolved.


## 4ccEditor source cross-check and platform byte-order boundary

The public [the4chancup/4ccEditor `pes18.cpp`](https://github.com/the4chancup/4ccEditor/blob/master/pes18.cpp) provides a second source-level structural comparison:

- `extract_player_entry18` advances by `0xBC` for an unchanged player record.
- `fill_player_entry18` reads a 4-byte ID at its record start, skips the 6 bytes through the nationality field, decodes the fixed player data, then reads the 46-byte name and 18-byte print/shirt-name fields before the appearance entry.
- The appearance-reference field is the first 4 bytes after the `0x74` player-data region, consistent with the X360 parser's offset `0x74`.
- This implementation assembles its numeric player ID least-significant byte first. The repository README describes it as a general PES 2015–2021 EDIT editor but does not establish that this exact ID byte order applies to the Xbox 360 source profile used here.

Accordingly, 4ccEditor is used to corroborate the `0xBC` stride and field placement, not to force little-endian interpretation on the X360 payload. The Xbox source must be resolved against same-platform references; the current dt36 comparison still gives BE 12,026 overlaps versus LE zero, but fails the pre-set coverage thresholds. Keep `id_endianness_selected=null`.


## PES18 database-source separation for follow-up ID validation

Historical PES18 editor documentation describes the game database as several distinct files rather than one monolithic player index:

- Main player records: `Player.bin` (with split variants such as `Player1.bin` through `Player6.bin` in some PC file lists).
- Player-to-team/roster links: `PlayerAssignment.bin` (also split into numbered variants in some PC file lists).
- Team metadata: `Team.bin`.
- Other related tables: `Coach.bin`, `Competition.bin`, `CompetitionEntry.bin`, `CompetitionRegulation.bin`, `Stadium.bin`, `Tactics.bin`, and `TacticsFormation.bin`.
- Appearance data: `PlayerAppearance.bin`, documented at a separate character appearance path.

The historical PES2018Editor notes say its data-file mode uses the PES18 DT10 database files and a separate DT36 PlayerAppearance source. The 2018 [DinoTem Editor 18 release notes from its developer](https://lagun-2.blogspot.com/2018/04/pcxboxps3-dinotem-editor-18-by.html) explicitly advertise PC/XBOX/PS3 support and list `Player.bin`, `PlayerAssignment.bin`, `PlayerAppareance.bin`, and `Team.bin` as separate editable files. These references justify searching and validating the tables separately, but they do not provide a source decoder or prove that the historical tool's field decoding applies unchanged to the current X360 patch release.

For the current X360 source, `Player.bin` is the next candidate for a roster-domain comparison, `PlayerAssignment.bin` for team membership, `Team.bin` for team identity, and `PlayerAppearance.bin` for appearance references. Do not promote any of these path names to a decoded database until the actual TOC entries, stored/extract sizes, raw payload bytes, record geometry, and source hashes have been independently verified.


## 36-package content.rar audit — directory and DpFileList results

The completed [PES2018 Extra Release Asset Audit run 51534460076](https://github.com/keeyx666/Native-Project/actions/runs/51534460076) verified all seven split-RAR volumes, reassembled the archive, and passed the archive integrity test. Its artifact is `pes2018-extra-release-assets-audit` (182,424,910 bytes; SHA-256 `c335aee2eb76157e38ac1c35dadec95241c45cdd9649410a61824bdd76ca16ec`).

### DpFileList / outer STFS relationship

- The DpFileList contains 64 fixed 48-byte slots, of which 36 are active and 28 are zero padding.
- The 36 active entries are uniquely named `00-ELITTEE_SOOCCER.cpk` through `35-ELITTEE_SOOCCER.cpk`, with priorities descending from 36 to 1.
- The exact filename join matched 36/36 DpFileList entries to exactly one STFS package. There are no duplicate DpFileList names, missing package names, or STFS packages not referenced by DpFileList.
- All 36 outer STFS packages passed CRC/block verification and the PES18 title/content/layout checks.

### Inner CPK directory coverage and database-path search

The sequential CPK batch reader fully parsed 19/36 inner CPK TOCs; 16 were partial and one failed. Across the 19 fully parsed directory listings, the retained `database_path_candidate_count` was zero for the known filenames (`Player.bin`, `PlayerAssignment.bin`, `Team.bin`, `Coach.bin`, `PlayerAppearance.bin`, `RefereeAppearance.bin`, and the listed competition/tactics tables) and `/pesdb/` paths. The complete directory lists for the parsed packages instead show audio, stadium, uniform, and stadium-adjacent assets. A second literal path scan of all 19 complete directory lists for `player`, `/pesdb/`, `team.bin`, `coach.bin`, `competition`, and `tactics` returned only two matches: `bra/sound/acb/10_PLAYER.acb` and `bra/sound/awb/10_PLAYER.awb` in package `00-ELITTEE_SOOCCER.cpk`. Those are commentary audio containers, not player database tables.

A separate nested character-asset probe initially reported 35/36 inner TOCs and 3,967 model/rig/material/texture path candidates, with 3,592 uncompressed raw files (113,694,966 bytes total) extracted under bounded per-file, per-package and archive budgets. Review found its TOC success counter was too permissive: it treated `CpkEtocInfo` (which has `LocalDir` metadata but no file rows) as a file-directory TOC because the table name contains the substring `toc`. The asset paths it extracted came only from tables with `FileName` rows, but the 35/36 success count is invalid and must not be used. The probe parser and regression tests have now been tightened to require the `FileName`, `FileOffset`, `FileSize`, and `ExtractSize` directory schema; the rerun is pending. The sequential batch reader's 19/36 full TOC count remains the current trusted count. The one failed and 16 partial package listings remain unresolved.

**Interpretation:** the 36-package RAR content set is not yet a proven source of the main player database tables. No known player/team database file was located in the 19 complete CPK TOCs, but the incomplete and failed TOCs prevent a repository-wide absence claim. The DpFileList match validates package membership and order, not the presence or completeness of a PES18 player database.

### EDIT save from the same RAR

The RAR's `EDIT00000000` STFS SAVE container and all 1,271 `data.bin` blocks passed integrity checks. Its `data.bin` is 5,203,344 bytes with SHA-256 `46c74d001c93d086c283e910b399b8eae3bf7e77deee14acb27f0d5c0373ab3b`, distinct from the same-sized callname ZIP member (`be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078`). The earlier generic PC EDIT/PESX parser rejected the RAR payload (PC count interpretation 29,515; full PESX type rejected). A separate X360 identity-only fallback was subsequently validated by [run 51538012678](https://github.com/keeyx666/Native-Project/actions/runs/51538012678): it indexed 19,315 players and 599 teams, with 19,312 non-empty player names, 19,306 non-empty shirt names, 19,191 non-zero appearance references, and 124 zero appearance references. Its exported X360 identity CSV is byte-for-byte identical to the earlier callname-ZIP identity CSV (19,315 rows; SHA-256 `f60eba26998ca22fb1179c234d87433d25272586d903c85e4b432f368385d35e`). All columns match by record index, including raw player ID bytes, both numeric endian candidates, player name, shirt name, and raw appearance-reference bytes. The underlying `data.bin` files are not byte-identical: RAR SHA-256 `46c74d001c93d086c283e910b399b8eae3bf7e77deee14acb27f0d5c0373ab3b`; callname ZIP SHA-256 `be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078`. This proves that both save sources carry the same indexed identity layer despite different payload hashes, not that their unparsed attributes/team data are identical.


## WESYS payload integrity cross-check from the 36-package artifact

The `content-rar-model-assets/decoded/wesys_decode_manifest.json` contains 1,918 entries that the workflow's decoder marked as WESYS-decoded. I independently read the corresponding raw files from the same artifact and checked the 16-byte wrapper, declared compressed/uncompressed sizes, and zlib stream termination:

- All 1,918 WESYS payloads decompress to a complete zlib stream (`eof=true`) with no unused/trailing bytes and no unconsumed tail.
- 1,304 headers match the two 32-bit length fields at offsets `0x08` and `0x0C` in little-endian order.
- 614 headers match those fields in big-endian order.
- No file mismatches both byte-order interpretations; the decoded length equals the declared expanded length in every case.
- The three observed 3-byte marker prefixes correlate with the size-word convention: `ff1001` = 1,304 LE entries; `011081` = 555 BE entries; `011001` = 59 BE entries.

This is an independent post-run validation of the WESYS files in this artifact, not a global statement that every PES18 WESYS variant uses only these wrappers. The current workflow decoder checks the WESYS signature and zlib decompression but does not itself enforce the declared size fields or reject trailing data. Therefore the above header/EOF results were computed separately; future WESYS decoding should make this validation part of the parser and its regression tests.


### Validated X360 identity fallback — run 51538012678

The fallback run finished successfully. Its X360 profile accepted the RAR save after the generic PC/PESX interpretations rejected it. The resulting identity CSV has SHA-256 `f60eba26998ca22fb1179c234d87433d25272586d903c85e4b432f368385d35e` and matches the earlier callname-ZIP identity CSV byte for byte. The 19,315 row-by-row identity matches mean the different `data.bin` hashes do not create a different player identity snapshot in the fields currently indexed.

The fallback intentionally remains identity-only: attributes are `not_decoded`, numeric player-ID byte order remains `selected=null`, and team assignments/transfers are not decoded. The equality of the raw four-byte player-ID and appearance-reference fields in 19,191 rows confirms byte-level field linkage within each record; it does not independently establish the numeric byte order or map all rows into the current DT36 appearance index.


## Exact-name callname token candidates against the X360 identity index

A conservative discovery helper was added:

- `tools/pes_model/pes18_callname_x360_name_crosscheck.py`
- `tools/pes_model/tests/test_pes18_callname_x360_name_crosscheck.py`

Using the 4,653-row callname token candidate CSV and the verified 19,315-row X360 identity CSV, exact normalized full-name/shirt-name matching produced:

- 1,553 tokens with exactly one X360 record candidate.
- 534 tokens with multiple exact-name X360 candidates (typically short or shared surnames).
- 2,566 tokens with no exact normalized name match.

The counts partition all 4,653 tokens. This is only a text-equality candidate list: a unique shirt-name match does not establish that the sound resource belongs to that player, and a surname collision is not forced to one record. The CSV retains record index, raw player ID bytes, both LE/BE numeric candidates, and source cue metadata so future evidence can be attached without losing ambiguity. `id_semantics_status` remains `not_established` and `id_endianness_selected` remains blank.

The parser regression workflow [run 51543487876](https://github.com/keeyx666/Native-Project/actions/runs/51543487876) passed: Python compilation succeeded and all 36 tests passed, including exact-name unique/ambiguous/unmatched cases, duplicate-token reporting, real CPK TOC schema recognition, and rejection of ETOC/ITOC/GTOC metadata as filename directories.

## Independent save-snapshot identity cross-check — 2026-12-24

The X360 identity index was independently generated from two different release inputs:

- Callname ZIP member `SAVE DATA/EDIT00000000/data.bin`: 5,203,344 bytes; SHA-256 `be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078`.
- `content.rar` STFS save member `EDIT00000000/data.bin`: 5,203,344 bytes; SHA-256 `46c74d001c93d086c283e910b399b8eae3bf7e77deee14acb27f0d5c0373ab3b`.

The two raw `data.bin` payloads are not byte-identical (their SHA-256 values differ). However, the independently generated identity CSVs are byte-identical: SHA-256 `f60eba26998ca22fb1179c234d87433d25272586d903c85e4b432f368385d35e`. All 19,315 rows match across every exported identity field:

- record index and record offset;
- raw four-byte player-ID field;
- LE and BE numeric candidates (both retained, neither selected);
- player name and shirt name;
- raw appearance-reference bytes, both numeric candidates, and presence flag.

This is strong cross-source corroboration of the **identity-table extraction** for these two save snapshots. It does not make the two underlying saves identical, settle the player-ID byte order, validate attributes or team assignments, or close the separate PlayerAppearance set-coverage gap. No new player mapping is inferred from this comparison.

## Independent 12-CPK base-release path inventory — 2026-12-24

A separate metadata-only scan checked the exact 12 CPK assets published in the leeyx-body-v11 Release. The scan completed with **12/12 TOC reports found, 12/12 directory schemas resolved**, and no unresolved package reports. It did not decompress or extract any CPK payload.

Evidence:
- Workflow run: [51560807281](https://github.com/keeyx666/Native-Project/actions/runs/51560807281) — SUCCESS.
- Tested commit:  d23ca3dbae9ce06606053c70cfc838a2449ef62b.
- Compact artifact: pes2018-pesdb-cpk-path-inventory, artifact ID 17757128781, 1,920 bytes; SHA-256 d6c2b4da63b1cbe1ba5ca4907c822dea4e660f94edb8095ba1173f96a3935850.
- The source CPK identities and SHA-256 values in the report match the Release asset manifest.

The exact filename/path scan found **two** database-path candidates, both in dt36_x36.cpk:

| CPK | Exact TOC path | Stored / expanded size | Relative FileOffset |
|---|---|---:|---:|
| dt36_x36.cpk | common/character0/model/character/appearance/PlayerAppearance.bin | 797,400 / 797,400 bytes | 65,536 |
| dt36_x36.cpk | common/character0/model/character/appearance/RefereeAppearance.bin | 2,100 / 2,100 bytes | 864,256 |

The other ten CPKs have zero exact known database-path matches. Across all twelve resolved TOCs, the scan found **no** Player.bin, Team.bin, or PlayerAssignment.bin (nor the related coach/competition/tactics database filenames). The PlayerAppearance.bin row corroborates the already-used DT36 extraction path and the 13,290-record appearance index described above; it is a separate domain from Player Attributes and Team Assignment.

The leeyx-body-v11 Release's top-level asset manifest includes CPKs dt32_x36, dt33_x36, dt34_x36, dt35_x36, dt36_x36, dt40_all, dt41_eng_all, dt42_x36, dt43_eng_x36, dt44_all, dt70_x36, and dt90_x36; it does **not** include a standalone dt10_x36.cpk. Other ZIP assets in that Release have not yet been exhaustively inspected for nested CPK/database payloads, so their contents remain unknown.

Historical PES18 editor references independently identify the missing roster-domain source as DT10: PC lists commonly name dt10_x64.cpk, while Xbox 360 workflow notes explicitly refer to dt10_x36.cpk. Those references guide the next search only; they are not evidence that a DT10 file is present in this project's assets. See the [PES 2018 file list](https://implyingrigged.info/wiki/Pro_Evolution_Soccer_2018/File_List) and [PES 2018 database merger notes](https://www.ketubanjiwa.com/2017/09/pes-2018-ps3-pc-live-update-to-database-merger-1-0.html).

**Next source gate:** locate and verify the matching Xbox 360 DT10 CPK (or the equivalent legal base-game data source), then run the same bounded TOC/path inventory before extracting any roster tables. Do not substitute the PC dt10_x64.cpk or merge PC IDs/attributes into the X360 dataset without an independently verified platform mapping.
