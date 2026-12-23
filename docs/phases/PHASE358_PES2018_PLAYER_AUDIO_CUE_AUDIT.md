# PHASE358 — PES2018 Player Audio Cue Audit

## Source and reproducibility
- Source CPK: `dt41_eng_all.cpk` from GitHub Release `leeyx-body-v11`.
- Release SHA-256: `fb5acc5f17c96b8b23ce0215cbc1ecf62750c4ee7b0c95b1a4c74876aa7b44cb`.
- Workflow: `.github/workflows/pes2018-audio-cpk-inventory.yml`.
- Successful run: `51278268458` on `KeeyX-Update`, commit `7216e8aed53fcabce062e9b3541fe74b0a1bd618`.
- Artifact: `pes2018-english-audio-candidates`, artifact ID `17639800744`, 4,831,437 bytes.
- The artifact was downloaded and its JSON cue inventory was inspected. It contains the full cue manifest and ten decoded WAV preview files (two previews per bank).

## ACB/AWB mapping result
Five banks were parsed. Each bank's ACB stream IDs matched every stream ID in its paired AWB:

| Bank | Cues | Waveforms | ACB IDs matched | Result |
|---|---:|---:|---:|---|
| `00_TEAM` | 3,623 | 3,623 | 3,623 / 3,623 | Complete |
| `10_PLAYER` | 18,924 | 18,924 | 18,924 / 18,924 | Complete |
| `20_MAIN` | 5,503 | 5,503 | 5,503 / 5,503 | Complete |
| `30_MAIN` | 2,574 | 2,574 | 2,574 / 2,574 | Complete |
| `40_MAIN` | 259 | 259 | 259 / 259 | Complete |
| **Total** | **30,883** | **30,883** | **30,883 / 30,883** | **Complete** |

The ten HCA preview clips decoded to WAV successfully. The current preview set is only a small technical sample; it has not been listened to and classified as names, goal shouts, or other spoken content.

## 10_PLAYER cue-name structure
- `10_PLAYER.acb` contains 18,924 cues and its paired AWB has 18,924 streams. The current report maps all 18,924 ACB stream IDs to AWB entries.
- 18,923 cue names contain an internal `R######` resource token and one cue name does not follow that pattern.
- The 18,923 parsed names fall into 18 cue-name families (for example `P0`, `PP0`, `PPA`, `PP1`, `P0A`, `PP2`, `PPC`, `PCR`, `P3`, `PPB`, `PPD`, `PSG`, `PGG`, `PST`, `PMA`, `PMB`, `PGK`, and `PIA`).
- Pattern parsing found 2,489 distinct numeric `R` tokens across these families. These are internal cue/resource identifiers. They have **not** been proven to be PES18 player IDs, card IDs, or roster indices.
- Suffixes such as `_01` and `_02` are preserved as distinct cues. They must not be collapsed into one player record without semantic validation.

## Newly audited callname-patch container (2026-12-23)
The release callname ZIP passed ZIP CRC testing. Its seven members include two nested CPKs and a save database:
- `dt41_eng_all.cpk`: 672,639,756 bytes (patch copy; distinct size from the 564,536,076-byte base release CPK).
- `dt40_all.cpk`: 157,056,090 bytes.
- `SAVE DATA/EDIT00000000/data.bin`: 5,203,344 bytes, plus small metadata/image/title entries and `Tutorial.txt`.

This establishes that the patch supplies a different audio-bank candidate and a save-data candidate worth inspecting. It does **not** establish that `data.bin` contains a valid player-ID mapping or that the changed CPK uses a compatible cue scheme.

The ZIP `bahasa_indo.zip` also passed CRC testing and contains one nested CPK, `dt20_eng_x36.cpk` (445,191 bytes). The `eng` token in its filename is not treated as evidence of the actual language.

The extended workflow `.github/workflows/pes2018-targeted-patch-assets-audit.yml` now:
1. extracts the two nested callname CPKs, `data.bin`, metadata and tutorial;
2. extracts the language CPK and scans its directory for bounded, uncompressed text-like candidates;
3. inventories callname `dt41`, base-release `dt41`, `dt40`, and language `dt20`;
4. extracts bounded ACB/AWB candidates from both callname and base `dt41`, maps them with the pinned ACB parser, and writes a cue-name diff;
5. probes `data.bin` for readable strings without assuming a schema.

The workflow run after this extension is still pending/in progress at the time of this documentation update. No cue-map comparison or player crosswalk result is claimed yet.

## Identity mapping status
No player-name mapping has been established from the ACB cue names alone. The existing `app/src/main/assets/player_names.tsv` maps large numeric card IDs to names; that format is not evidence that the six-digit `R` tokens are the same identifier namespace. Do not join them by numeric resemblance, suffix, order, or guessed arithmetic.

The callname ZIP's outer container and nested files have now been inventoried; its altered `dt41` bank and `data.bin` are under deeper audit, but no bridge from `R` resource IDs to PES18 player IDs/names has been verified. The `content.rar` container is integrity-verified and listed but not semantically extracted. The language ZIP's outer container is verified and its nested `dt20` CPK is still under directory/string audit. The APK remains container-only and was not installed or executed. Any ID crosswalk still needs independent evidence.

## Native integration boundary
- `MatchCommentary.java` currently uses Android Text-to-Speech.
- No HCA cue has been connected to a native match event.
- Keep TTS as the current fallback. Do not replace it with guessed cue mappings.
- No new player audio assets have been copied into Android production assets.
- Any future runtime integration must handle language choice, cue availability, missing audio fallback, asynchronous preparation, playback overlap/interruption, lifecycle release, and bounded caching. The full 18,924-stream bank should not be loaded into memory at once.

## Next validation
1. Review the new callname-patch vs base-release ACB/AWB cue-name diff and bank mapping results.
2. Inspect extracted `data.bin` and the PES18 player database for an explicit bridge from `R` tokens to PES18 player IDs or names.
3. Inspect language CPK string candidates and verify actual locale using decoded values, not filenames.
4. Build a machine-readable candidate crosswalk with original evidence path and hash for every supported mapping.
5. Validate representative mappings with independent metadata and decoded-audio listening; mark unmatched or ambiguous rows unresolved.
6. Only after a crosswalk is validated, implement a small native cue resolver and playback/cache layer with unit tests. Keep TTS as fallback.

## Status
ACB/AWB structural mapping is complete for all five banks, and ten preview samples decoded. Player identity mapping, semantic audio classification, and native PES18 callname playback remain **not validated**.
