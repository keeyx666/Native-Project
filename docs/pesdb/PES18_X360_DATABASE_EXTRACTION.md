# PES18 X360 original PESDB extraction and validation

Status: **extracted and schema-validated**  
Branch: `KeeyX-Update`  
Source Release: `leeyx-body-v11`  
Extraction workflow run: [51602290350](https://github.com/keeyx666/Native-Project/actions/runs/51602290350)  
Metadata artifact: `pes18-x360-database-extraction-metadata` (artifact ID `17774422569`)

## Verified source chain

- Split Release assets: seven `content.rar.part1`–`part7` volumes. Each part digest was checked against the release manifest.
- Reassembled `content.rar`: 11,761,530,964 bytes; SHA-256 `da6ed76cc5e195fd83ffea07f60d49c9255abe9b8f1a8e880bd129981788e6ad`.
- The exact same RAR SHA-256 had already passed a full 7-Zip archive test in the preceding extraction audit.
- Nested member: `content/0000000000000000/4A3007D3/00000001/35-ELITTEE_SOOCCER.cpk`.
- Outer STFS package: 45,817,856 bytes; SHA-256 `d3ae3980ee1f6edca474029127aefec8d18df3488c02e513e9300b60fbe2cac9`; STFS magic `CON `.
- Inner CPK: SHA-256 `b6b2d43597356c0a9d15bbaaa57b2a2364d859206f147db2bcdccd69cab4841b`.

## CPK and WESYS validation

- CPK entry offsets use the format-defined `ContentOffset + FileOffset` base.
- CRI CPK file CRC uses the multiply-add hash seeded with the stored `FileSize`; the three core file CRCs match their TOC CRC fields exactly.
- WESYS 16-byte headers and zlib streams were decoded with bounded output and exact declared-size checks.
- CPK inventory: 136 PESDB `.bin` candidates; 44 non-empty payloads extracted and validated, 92 zero-byte placeholders, 0 rejected entries.

## Core tables

| Table | Decoded size | Record stride | Records | Unique IDs / links | TOC CRC |
|---|---:|---:|---:|---:|---|
| `Player.Bin` | 3,563,712 | 192 | 18,561 | 18,344 player IDs; 217 duplicate records reported | `A985AA97` — match |
| `PlayerAssignment.bin` | 244,192 | 16 | 15,262 | 15,262 unique player/team links; 14,329 unique players | `B3448D8E` — match |
| `Team.bin` | 793,800 | 1,400 | 567 | 567 unique team IDs | `3EF6D1E6` — match |

Decoded payload SHA-256:

- `Player.Bin`: `530937ddb63b3615c51103a8c2531cdbe5701f2ce4350619e41e21319fbfd2e4`
- `PlayerAssignment.bin`: `9e067278c7c416bf15582a8933a3738b0216ddb86004e2a576ddc9c204cb248d`
- `Team.bin`: `b30a08fea25a00946a405dc126b15573447fe50eb9d37c348d110b6438aba809`

## Referential validation and duplicate handling

- All 15,262 assignment rows resolve to an existing Player ID and Team ID.
- No duplicate player/team assignment links were found.
- No duplicate Team IDs were found; all 567 team records have an English name.
- All 18,561 player records have a decoded display name.
- `Player.Bin` contains 217 extra records whose ID values repeat (18,344 unique IDs). These records are preserved and reported with record-index/name samples; they are not deduplicated or silently discarded. The assignment cross-reference still resolves completely.

## Scope and safeguards

- This work is limited to PES parsers, extraction, tests, and PES documentation. No UI files were changed.
- No raw game binary payload is included in the workflow artifact; only metadata, hashes, record counts, and validation evidence are published.
- The existing PESDB Release Data Pack mapping/curation pipeline was not rebuilt or modified.
- `main` was not changed.
