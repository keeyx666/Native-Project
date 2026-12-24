# PES18 X360 PESDB extraction and schema validation

Status: **payload extracted; three core schemas and cross-references validated**  
Branch: `KeeyX-Update`  
Validated HEAD: `edf5acf73ab76c4376da339d0b93fe0619bda02f`  
Source Release: `leeyx-body-v11`  
Extraction workflow: [run 51604020952 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51604020952)  
Parser regression: [run 51603867542 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51603867542)  
Native unit tests and debug APK: [run 51604020959 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51604020959)  
Metadata-only artifact: `pes18-x360-database-extraction-metadata` (artifact ID `17775921143`).

## Verified source chain

- Seven Release assets, `content.rar.part1`–`part7`, were downloaded through the authenticated GitHub asset API and checked against the split manifest.
- Reassembled `content.rar`: 11,761,530,964 bytes; SHA-256 `da6ed76cc5e195fd83ffea07f60d49c9255abe9b8f1a8e880bd129981788e6ad`.
- Nested member: `content/0000000000000000/4A3007D3/00000001/35-ELITTEE_SOOCCER.cpk`.
- Outer STFS package: 45,817,856 bytes; SHA-256 `d3ae3980ee1f6edca474029127aefec8d18df3488c02e513e9300b60fbe2cac9`; STFS magic `CON `.
- Inner CPK: `35-ELITTEE_SOOCCER.cpk`, 45,491,576 bytes; SHA-256 `b6b2d43597356c0a9d15bbaaa57b2a2364d859206f147db2bcdccd69cab4841b`.

This proves the contents of this particular STFS/CPK source chain. It does **not** establish that this file is the official standalone `dt10_x36.cpk` from a verified original PES 2018 Xbox 360 Europe disc dump. Keep that provenance boundary explicit; do not label these files as the canonical DT10 database.

## CPK and WESYS validation

- CPK entry offsets use the format-defined `ContentOffset + FileOffset` base (`ContentOffset = 2048`).
- The source CPK has file CRC enabled. For this exact CPK hash, all 44 non-empty database candidates match their TOC CRC when the CRI file CRC is seeded with the stored `FileSize`; the seed-zero variant matched 0 of 44. This is an observed, source-specific result, not a universal rule for every CPK/`CrcMode`.
- WESYS 16-byte wrappers and zlib streams were decoded with bounded output, exact compressed-size checks, zlib EOF/trailing-data checks, and exact declared output-size checks.
- Inventory: 136 PESDB `.bin` candidates; 44 non-empty entries extracted and validated; 92 zero-byte placeholders; 0 rejected entries.
- No raw game binary payload is included in the CI artifact; it contains metadata, hashes, record counts, and validation evidence only.

## Core tables

Xbox 360 console DWORDs are read big-endian. This agrees with the console-to-PC byte-swap operations in the legacy [PES MultiConverter database conversion code](https://github.com/smeagol75/Multiconverter/blob/master/converter.vb). The parser leaves undocumented fields untouched.

| Table | Decoded bytes | Record stride | Records | Identity summary | TOC CRC |
|---|---:|---:|---:|---|---|
| `Player.Bin` | 3,563,712 | 192 | 18,561 | 18,344 unique IDs; 217 repeated-ID records reported | `A985AA97` — match |
| `PlayerAssignment.bin` | 244,192 | 16 | 15,262 | 15,262 unique player/team links; 14,329 unique players; 567 teams | `B3448D8E` — match |
| `Team.bin` | 793,800 | 1,400 | 567 | 567 unique IDs | `3EF6D1E6` — match |

### Identity field interpretation

- `Player.Bin`: big-endian unsigned 32-bit player ID at record offset 8; observed ID range 91–379,683. All 18,561 records have a decoded display name; there are no UTF-8 replacement records.
- `Team.bin`: big-endian unsigned 32-bit team ID at record offset 8; observed ID range 1–5,288. All 567 records have an English name; there are no UTF-8 replacement records.
- `PlayerAssignment.bin`: the first three big-endian DWORDs carry the entry, player, and team identities. The final four bytes are retained as an opaque mixed bitfield, not misread as an ordinary fourth ID.

### Duplicate and reference handling

- `Player.Bin` has 18,561 records and 18,344 unique player IDs: 217 repeated-ID records are reported with record/name samples. They are preserved; no record is silently discarded.
- All 15,262 PlayerAssignment rows resolve to an existing Player ID and Team ID.
- There are 15,262 unique player/team links and no duplicate links.
- All 567 Team IDs are unique.
- The 217 repeated Player IDs do not prevent assignment cross-reference validation.

Decoded payload SHA-256:

- `Player.Bin`: `530937ddb63b3615c51103a8c2531cdbe5701f2ce4350619e41e21319fbfd2e4`
- `PlayerAssignment.bin`: `9e067278c7c416bf15582a8933a3738b0216ddb86004e2a576ddc9c204cb248d`
- `Team.bin`: `b30a08fea25a00946a405dc126b15573447fe50eb9d37c348d110b6438aba809`

## Scope and safeguards

- Work is limited to PES parsers, extraction workflow, regression tests, and PES documentation. No UI or Music Player files were changed.
- `main` was not changed; work remains on `KeeyX-Update`.
- The PESDB Release Data Pack mapping/curation pipeline was not rebuilt or modified.
- This is extraction/schema evidence for the nested `35-ELITTEE_SOOCCER.cpk` source only. It is not yet a verified official DT10 source pack and must not be silently promoted into production assets.
