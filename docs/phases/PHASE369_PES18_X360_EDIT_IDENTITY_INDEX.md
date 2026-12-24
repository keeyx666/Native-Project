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

Both numeric interpretations of the four ID bytes are unique. The big-endian candidates are strictly increasing in record order, while little-endian candidates are not. This strongly favors big-endian ordering, but the parser deliberately keeps the selection unresolved until the verified `PlayerAppearance.bin` index from `dt36_x36.cpk` is compared with both candidate sets.

## Statistics and roster limits

- This phase exports identity fields only: raw ID bytes, both numeric ID candidates, player name, shirt name, and raw appearance-reference bytes.
- Attributes, positions, skills, overall rating, team assignments, transfers, and commentary-name linkage are **not** decoded or claimed.
- No record is mapped to a PESDB/eFootball card ID.
- The 4,653 callname R-token candidates remain audio/name evidence only; their association with player IDs is not established here.

## Automation and validation

The targeted release-audit workflow now:
1. Parses the X360 identity table after ZIP extraction.
2. Downloads `dt36_x36.cpk` from the same pinned Release and verifies its size and SHA-256 against the Release manifest.
3. Uses the existing CPK mapper to locate/extract `PlayerAppearance.bin` when present.
4. Compares both EDIT ID-endianness candidates with that index. It selects a byte order only if coverage thresholds strongly distinguish one candidate; otherwise the report stays inconclusive.
5. Uploads the CSV and JSON audit reports as a workflow artifact.

Unit tests cover valid X360 table geometry, the appearance-reference raw-byte relation, invalid UTF-8, duplicate IDs, reserved-capacity rejection, and strong-versus-weak ID cross-check results.

## Status

Identity-field indexing is ready for source audit. This is not yet a complete or production-ready PES18 database pack. Data Pack 0.3.0 remains the separate 30-row PESDB/eFootball mapping release. The next production-data task depends on decoding the remaining CPK database files and validating attribute, position, team-assignment, and transfer schemas against a known reference.
