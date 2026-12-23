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

### First nested-CPK comparison results
The completed targeted audit run `51314138549` extracted the nested CPKs and compared their ACB cue inventories against the base release CPK.

| Bank | Base cues | Callname patch cues | Cue-name change |
|---|---:|---:|---|
| `00_TEAM` | 3,623 | 3,623 | Identical sequence |
| `10_PLAYER` | 18,924 | 32,760 | 13,836 added names; none removed |
| `20_MAIN` | 5,503 | 5,503 | Identical sequence |
| `30_MAIN` | 2,574 | 2,574 | Identical sequence |
| `40_MAIN` | 259 | 259 | Identical sequence |
| **Total** | **30,883** | **44,719** | **13,836 additional cue names** |

For `00_TEAM`, `20_MAIN`, `30_MAIN`, and `40_MAIN`, all patch ACB stream IDs mapped to their paired AWB entries. The patch `10_PLAYER.acb` contains 32,760 cues, but its AWB was not present in the initial bounded extraction output. The CPK directory does contain `10_PLAYER.awb` at 326,322,608 bytes; it exceeded the first extractor's per-file cap of 256 MiB. Therefore the initial report's `awb: null` for this bank means **not extracted under the initial size cap**, not that the CPK has no AWB. The workflow cap has been raised to 400 MiB and the full patch-bank mapping is being rerun.

The 13,836 added names are ACB cue-name additions only. They do not prove that those clips are correctly paired, contain spoken names, or correspond to PES18 player IDs. Do not generate an ID crosswalk from the cue strings alone.

### dt40 and save-data discoveries
The callname ZIP's nested `dt40_all.cpk` contains 39 directory entries. They include `EditPlayerName_*.bin` banks for multiple locale tags (including ENG, FRA, BRA, JPN and others), `EditTeamName_*.bin` banks, and menu sound ACB/AWB files. The `EditPlayerName_ENG.bin` entry is 378,064 bytes. This is a high-priority candidate for a name/voice lookup structure, but no player ID or cue ID field has been established from its filename or position.

The callname `EDIT00000000/data.bin` is 5,203,344 bytes. A bounded raw-string probe found 53,214 ASCII strings and 122 broad name/call-related candidates, including recognizable player-name strings. No `R######` token appeared in that filtered set; this does not exclude binary or compressed references that are not printable strings. The save-data schema and any identifier linkage remain unknown.

### Indonesian archive candidate findings
The nested `dt20_eng_x36.cpk` has six entries, including `eng/string/all.str` and `eng/string/staff_list.str`, plus four menu-resource binaries. All six raw stored/unpacked entries (436,209 bytes total) were extracted. The simple ASCII/UTF-16 string heuristic did not identify readable locale strings. The archive path uses an `eng` directory, but neither the path nor the ZIP name proves the actual language; the next audit attempts CRI UTF parsing of the `.str` files before classifying it.

The extended workflow `.github/workflows/pes2018-targeted-patch-assets-audit.yml` now:
1. extracts the two nested callname CPKs, `data.bin`, metadata and tutorial;
2. extracts the language CPK and scans its directory for bounded, uncompressed text-like candidates;
3. inventories callname `dt41`, base-release `dt41`, `dt40`, and language `dt20`;
4. extracts bounded ACB/AWB candidates from both callname and base `dt41`, maps them with the pinned ACB parser, and writes a cue-name diff;
5. probes `data.bin` for readable strings without assuming a schema.

The workflow run after this extension is still pending/in progress at the time of this documentation update. No player-ID crosswalk or semantic audio classification is claimed. The first ACB comparison is recorded above; the patch `10_PLAYER.awb` and locale/name-bank decoding are still being rechecked with a higher extraction cap and CRI UTF probes.

## Identity mapping status
No player-name mapping has been established from the ACB cue names alone. The existing `app/src/main/assets/player_names.tsv` maps large numeric card IDs to names; that format is not evidence that the six-digit `R` tokens are the same identifier namespace. Do not join them by numeric resemblance, suffix, order, or guessed arithmetic.

The callname ZIP's outer container and nested files have now been inventoried; its altered `dt41` bank and `data.bin` are under deeper audit, but no bridge from `R` resource IDs to PES18 player IDs/names has been verified. The `content.rar` container is integrity-verified and listed but not semantically extracted. The language ZIP's outer container is verified and its nested `dt20` CPK is still under directory/string audit. The APK remains container-only and was not installed or executed. Any ID crosswalk still needs independent evidence.

## Full EditPlayerName → 10_PLAYER token crosswalk candidate (2026-12-23)
The successful targeted audit run #7 (`51315107202`, artifact `17655990174`) parsed the complete English `EditPlayerName_ENG.bin` bank and compared its resource tokens with the base and callname-patch `10_PLAYER.acb` cue names.

| Metric | Result |
|---|---:|
| Printable ASCII strings in `EditPlayerName_ENG.bin` | 9,519 |
| Adjacent cue-code/name candidate pairs | 4,653 |
| Unique six-digit R resource tokens in the name bank | 4,653 |
| Tokens with more than one different adjacent name | 0 |
| Candidate resource tokens present in patch `10_PLAYER` | 4,653 / 4,653 |
| Patch `10_PLAYER` unique R tokens | 5,532 |
| Patch cue-token coverage from this name bank | 84.11% |
| Tokens also present in base `10_PLAYER` | 1,669 |
| Tokens introduced relative to base and present in name bank | 2,984 / 3,043 |
| Newly introduced patch tokens without an ENG name-bank token | 59 |

The bank's repeated structure includes values such as `E_A1_P0_R006566` followed by `ABATE`; the exact `R006566` token occurs in several `10_PLAYER` cue families. Another example is `E_A1_P0_R070572` followed by `AABAN`; `R070572` is absent from the base cue bank but occurs in six patch `10_PLAYER` cue names. The parser found 4,653 distinct tokens and no conflicting names in this adjacent-string pass.

This is a strong **candidate resource-token-to-player-name crosswalk** because the six-digit token is repeated exactly in the cue identifiers and the menu name bank. It does not yet prove that `R######` is a PES18 player ID or the same numeric namespace as KeeyX card IDs. It also does not prove which recorded HCA waveform speaks that name; cue families and suffix variants still need audio audition and event-role classification.

A separate exact-name join to the native `app/src/main/assets/player_names.tsv` catalog was completed in targeted audit run #9 (`51315816641`, artifact `17655991098`). The catalog had 4,093 lines including its header and SHA-256 `100db0c2488715429039a665b9a77f05d0d1b15c`. The join normalizes case and diacritics, then requires the full candidate display name to match exactly; it does not fuzzy-match surnames.

| Native catalog join result | Count |
|---|---:|
| Exact normalized name match to exactly one card ID | **135** |
| Exact normalized name match to multiple card IDs | **40** |
| No exact name match in native catalog | **4,478** |
| Total resource-token/name candidates | **4,653** |

Examples of unique exact-name candidates include `R000557 → PARK JI SUNG → 88033407929774`, `R000729 → ROBBIE KEANE → 88029918268847`, `R001624 → ROBERTO CARLOS → 88046292831692`, and `R007511 → MESSI → 89139881967667`. The 40 ambiguous name matches are retained with all matching card IDs; no ID was selected for those rows. The 4,478 unmatched rows may include single surnames, alternate spellings, abbreviations or names not present in the native catalog; they are not guessed.

This provides **135 exact-name candidate links to KeeyX card IDs**, not a complete player-ID mapping and not a proven equality between a PES18 internal ID and a KeeyX card ID. The 4,653 resource-token/name pairs are still a separate layer from audio playback: HCA clips have not yet been auditioned and classified per cue.

The targeted audit workflow now publishes both JSON and CSV crosswalks in its artifact. Run #10 (`51316422389`) succeeded on commit `c3968940dede22869e8ca29399432c0feaf48e18`; artifact ID `17655343738` includes `reports/callname-r-token-name-crosswalk-candidate.csv` and the full JSON evidence report. The CSV contains all 4,653 token/name rows, base/patch cue presence, cue counts, and exact native card-name matches.

## Native integration boundary
- `MatchCommentary.java` currently uses Android Text-to-Speech.
- No HCA cue has been connected to a native match event.
- Keep TTS as the current fallback. Do not replace it with guessed cue mappings.
- No new player audio assets have been copied into Android production assets.
- Any future runtime integration must handle language choice, cue availability, missing audio fallback, asynchronous preparation, playback overlap/interruption, lifecycle release, and bounded caching. The full 18,924-stream bank should not be loaded into memory at once.

## Next validation
1. Review the new callname-patch vs base-release ACB/AWB cue-name diff and bank mapping results.
2. Inspect exact-name joins against `player_names.tsv` and the PES18 database for an independently supported bridge from the R token/name pair to a stable PES18 player ID or KeeyX card ID.
3. Inspect language CPK string candidates and verify actual locale using decoded values, not filenames.
4. Build a machine-readable candidate crosswalk with original evidence path and hash for every supported mapping.
5. Validate representative mappings with independent metadata and decoded-audio listening; mark unmatched or ambiguous rows unresolved.
6. Only after a crosswalk is validated, implement a small native cue resolver and playback/cache layer with unit tests. Keep TTS as fallback.

## Status
ACB/AWB structural mapping is complete for all five banks, and ten preview samples decoded. Player identity mapping, semantic audio classification, and native PES18 callname playback remain **not validated**.
