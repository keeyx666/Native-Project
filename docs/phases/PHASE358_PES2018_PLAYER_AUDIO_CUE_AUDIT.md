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

## Identity mapping status
No player-name mapping has been established from the ACB cue names alone. The existing `app/src/main/assets/player_names.tsv` maps large numeric card IDs to names; that format is not evidence that the six-digit `R` tokens are the same identifier namespace. Do not join them by numeric resemblance, suffix, order, or guessed arithmetic.

The separate release assets `pes18_elitevippatch_upd2627_callname.1.zip`, `content.rar`, `bahasa_indo.zip`, and the PES18 port APK still require their own internal content audit. In particular, the callname patch or a PES18 player database must provide an independently verifiable bridge from the internal `R` resource ID to a PES18 player identifier/name.

## Native integration boundary
- `MatchCommentary.java` currently uses Android Text-to-Speech.
- No HCA cue has been connected to a native match event.
- Keep TTS as the current fallback. Do not replace it with guessed cue mappings.
- No new player audio assets have been copied into Android production assets.
- Any future runtime integration must handle language choice, cue availability, missing audio fallback, asynchronous preparation, playback overlap/interruption, lifecycle release, and bounded caching. The full 18,924-stream bank should not be loaded into memory at once.

## Next validation
1. Finish the Release audit for the callname patch and inspect its complete archive tree, nested containers, names, IDs, and hashes.
2. Search the audited patch and PES18 database sources for a table that explicitly maps `R` tokens to PES18 player IDs or names.
3. Build a machine-readable candidate crosswalk with the original evidence path and hash for every mapping.
4. Validate representative mappings using independent metadata and decoded audio listening; mark unmatched or ambiguous rows as unresolved.
5. Only after the crosswalk is validated, implement a small native cue resolver and playback/cache layer with unit tests. Keep TTS as fallback.

## Status
ACB/AWB structural mapping is complete for all five banks, and ten preview samples decoded. Player identity mapping, semantic audio classification, and native PES18 callname playback remain **not validated**.
