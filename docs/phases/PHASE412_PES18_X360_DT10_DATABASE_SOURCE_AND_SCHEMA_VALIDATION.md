# Phase 412 — PES18 X360 DT10 CPK database extraction and schema validation

Date: 2026-12-26  
Branch: `KeeyX-Final`  
Input: user-uploaded `dt10_x36.cpk`

## Source identity

- File size: 1,105,920 bytes.
- SHA-256: `c28ff1ca2f850205c36bb1655c94a687afeb5e96e5402ae122b0ce58cc6e965c`.
- CPK signature: `CPK `.
- The supplied filename and decoded contents are consistent with a PES18 X360 database CPK. The upload itself was not independently attested against a retail-disc image or a full-disc dump; preserve that provenance limitation.

## CPK directory and payload validation

The encrypted CRI UTF header and TOC were decrypted and parsed. The reader uses the CPK UTF XOR stream already implemented in `tools/pes_model/cpk_utf_inventory.py` and `tools/pes_model/cpk_sparse_utf_inventory.py`. The CPK file-offset base is `min(ContentOffset, TocOffset)`, consistent with the CPK directory reader behavior documented in CriPakTools.

- Header table: `CpkHeader`.
- Directory table: `CpkTocInfo`.
- Header `Files`: 136; TOC rows: 136.
- `ContentOffset`: 10,240 (`0x2800`).
- `TocOffset`: 2,048 (`0x0800`).
- `TocSize`: 6,592 (`0x19C0`).
- `Align`: 2,048; `CpkMode`: 1; `Codec`: 0.
- CPK file payload absolute range uses `TOC.FileOffset + 2,048`.
- 41 entries have nonzero stored size; 95 are empty placeholders.
- 38 WESYS-wrapped payloads were decoded: 37 strict zlib streams and one uncompressed WESYS payload.
- Three non-WESYS payloads were preserved raw.
- All 41 nonempty entries passed file-bound and stored-size checks. WESYS zlib entries passed exact compressed-length, zlib EOF, and declared decoded-size checks.
- Total decoded WESYS bytes: 4,625,816.

The directory entries point to `common/etc` and `common/etc/pesdb`. The CPK's nonempty payload set is a database/table set, not a player BODY model or animation package.

## Player, team and assignment schema results

The three core files match the repository's existing PES18 record geometry and field offsets. Actual DT10 values establish **big-endian** IDs and assignment words.

| Table | Record stride | Records | Unique identities / links | Validation |
|---|---:|---:|---:|---|
| `Player.bin` | 192 bytes | 12,354 | 12,354 unique player IDs | No zero/duplicate IDs; all names present; no UTF-8 replacement |
| `Team.bin` | 1,400 bytes | 476 | 476 unique team IDs | No zero/duplicate IDs; all names present; no UTF-8 replacement |
| `PlayerAssignment.bin` | 16 bytes | 12,869 | 12,869 unique player-team links; 12,218 unique players across 474 teams | Zero missing player/team references; no duplicate links |

Endian evidence:
- `Team.bin` first five IDs decode big-endian as 1–5, with the corresponding names Ireland, Northern Ireland, Scotland, Wales and England.
- The first `Player.bin` ID bytes `00 00 02 E9` decode as player ID 745 and pair with the readable name `A. HUGHES`; interpreting those bytes little-endian produces an implausible high-bit value.
- Big-endian decoding of every `PlayerAssignment.bin` row resolves all player and team references against the primary tables.
- This is consistent with the big-endian PES18 X360 EDIT identity/team evidence recorded in Phase 372. No endian auto-detection or inference from numeric ordering is used.

### Additional `*4` tables

| Table | Record stride | Records | Unique identities / links | Validation |
|---|---:|---:|---:|---|
| `Player4.bin` | 192 bytes | 936 | 936 unique player IDs | No zero/duplicate IDs; all names present |
| `Team4.bin` | 1,400 bytes | 32 | 32 unique team IDs | No zero/duplicate IDs; all names present |
| `PlayerAssignment4.bin` | 16 bytes | 936 | 936 unique player-team links | Zero missing player/team references; no duplicate links |

Cross-set comparison:
- `Player4.bin` has 21 IDs overlapping `Player.bin` and 915 IDs not present in the primary Player table.
- `Team4.bin` has zero ID overlap with `Team.bin`; all 32 IDs are distinct from the primary set.
- All 936 additional assignment rows resolve within the `Player4.bin` / `Team4.bin` pair.
- The `4` suffix is retained as source naming. This phase does not infer the game's exact runtime merge/override semantics for these tables.

Assignment fourth-word/flags values are preserved as raw big-endian 32-bit values. Their semantic bit meanings are not decoded.

## Other database entries

The archive also contains additional database files including `Boots.bin`, `Boots3.bin`, `Coach.bin`, `Coach4.bin`, `Competition.bin`, `Competition4.bin`, `CompetitionEntry.bin`, `CompetitionRegulation.bin`, `Country.bin`, `Derby.bin`, `Glove.bin`, `Stadium.bin`, `Stadium3.bin`, `Tactics.bin`, `TacticsFormation.bin`, `TeamColor.bin`, and related `*3`/`*4` tables. Their payload wrappers were decoded or preserved according to the manifest, but their internal record schemas and semantics are not promoted as validated by this phase.

## Parser correction and CI

The previous `tools/pes_model/pes18_pesdb.py` used little-endian `<I` / `<4I` for player IDs, team IDs and assignment words. That interpretation preserved matching raw-byte relationships but reported the wrong numeric identities. It now uses big-endian `>I` / `>4I` and explicitly reports the endianness in its results.

- Updated fixtures in `tools/pes_model/tests/test_pes18_pesdb.py` to encode big-endian values.
- Added `KeeyX-Final` to the PES18 parser regression workflow branch filter.
- PES18 Parser Regression run [#51935066126](https://github.com/keeyx666/Native-Project/actions/runs/51935066126): **SUCCESS**.
- Parser compilation passed; all 162 tests passed, including the revised database tests.

## Output artifacts

- Full decoded/raw archive and CPK inventory: `dt10_x36_unpacked.zip`.
- Schema and CSV validation pack: `dt10_x36_database_validation_pack.zip`.
- The validation pack contains base and `*4` player, team and assignment CSV exports plus the JSON validation summary.
- No game database binaries or CSV exports were committed into production app assets or an Android APK.

## Scope boundary / next work

- DT10 source acquisition and primary Player/Team/PlayerAssignment extraction/schema validation are no longer blocked for this uploaded CPK.
- The full semantic decode of player attributes, positions, skills, weak foot, tactics, formations, coaches, boot model/color references and other tables remains incomplete.
- This CPK contains no BODY model, skeleton, ASK, FRIG, GANI or MTAR animation clips. It cannot establish the animated binding for `dsk_foot_r` / `sk_foot_r`.
- Continue BODY animation source discovery in the appropriate character/model/animation CPKs. Keep the existing boots alias as rest-pose diagnostic only until animation-track evidence proves it.
- Do not treat this forensic export as an approved production database pack until table semantics, release mapping, schema-versioning and runtime synchronization are independently validated.
