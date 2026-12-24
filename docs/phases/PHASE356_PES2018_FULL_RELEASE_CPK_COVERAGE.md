# PHASE356 — PES2018 Full Release CPK Coverage Correction

## Source of truth
Release: `leeyx-body-v11`  
Release page: https://github.com/keeyx666/Native-Project/releases/tag/leeyx-body-v11

The release manifest contains these PES2018 CPK assets:

| Asset | Size (bytes) | SHA-256 |
|---|---:|---|
| dt32_x36.cpk | 267567962 | 4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b |
| dt33_x36.cpk | 43335503 | 9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032 |
| dt34_x36.cpk | 210993034 | bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4 |
| dt35_x36.cpk | 101075947 | 39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51 |
| dt36_x36.cpk | 1720875070 | 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347 |
| dt40_all.cpk | 156810330 | d47885e08f2f356f3397722fa2804fb5694d93975369afc936ba63b5fed61f7b |
| dt41_eng_all.cpk | 564536076 | fb5acc5f17c96b8b23ce0215cbc1ecf62750c4ee7b0c95b1a4c74876aa7b44cb |
| dt42_x36.cpk | 68122 | caf501f13f72f86cec5be8a56abb70ad5912a5c287b156e8d2cb80bec86a2807 |
| dt43_eng_x36.cpk | 264302 | bfdef6cb5b1bad2bfff78fe3fd348d92e0300daa839ba7da3495442078671629 |
| dt44_all.cpk | 881862840 | e4ef242f511dab103804ed4e2e62ff464840b8ba402a7e043e748568a6f5e87e |
| dt70_x36.cpk | 416431776 | 6bc70f45d0f3bad14b5b67c86eb5de917ccabbb7e95843944da0da4e62daa095 |
| dt90_x36.cpk | 1819080 | 2900002264f39493102116593be050b882a8099c588d661dee216963ab39b786 |

The release also contains optional/adjacent packages (Master League archives, pitch/scoreboard patches, soundtrack, and `MINI.PATCH.PES18.V1.zip`). The mini patch is an update package, not a substitute for the full CPK inventory.

## Additional release archives — source manifest
The live release also contains the following research inputs. Sizes and SHA-256 digests below are from GitHub Release asset metadata, not yet a statement that the contents have been semantically validated.

| Asset | Size (bytes) | SHA-256 |
|---|---:|---|
| `0.zip` | 2798624 | 04d642ba059d6912b5e0423793b9fcc8fb56e2b6f87938f4fab1c52bbd661699 |
| `content.rar.split_metadata.json` | 1699 | 1b5027d09acd0ada9d338ad2afd2efde626732bc03472a7e5322c16d04cae67c |
| `pes18_elitevippatch_upd2627_callname.1.zip` | 807992368 | d837a165edfe96986b4586605269c99205b3000b6be66971ad28e0a35b9cb4ab |
| `bahasa_indo.zip` | 442197 | 38823c4d46f95286823ba593c384045533b9e254fe149c54f64a98f9fff0c07a |
| `PES_2018_P_com.pes2018.port_V_v1.0-22.12.1905.apk` | 182558222 | afbe04a59c89dfb414fa46ee54523b8619a0c80c7a35c65c4681ec55fc20a167 |

`content.rar` is published as seven ordered split files (`content.rar.part1` through `content.rar.part7`), totalling 11,761,530,964 bytes. Each part has its own SHA-256 digest in the live release metadata. The split metadata file must be parsed before the volumes are reassembled; the workflow verifies each part against the release digest before concatenation.

**Reference-only boundary:** `0.zip` and the model-v11 material are technical comparison/reference sources only. They are not PES18 production inputs and must not be copied into the production asset set. The callname patch, Indonesian-language ZIP, content RAR, and APK remain untrusted research inputs until archive integrity, internal contents, compatibility, provenance, and authorization are checked. The APK is inspected as a container only; it must not be installed or executed as part of this audit.

The dedicated audit workflow is `.github/workflows/pes2018-extra-release-assets-audit.yml`. It verifies release hashes, inventories ZIP contents without installing the APK, and records the RAR split metadata and integrity checks.

## Completed extra-archive integrity and container inventory (2026-12-23)
Workflow run `51311938905` completed successfully. The seven `content.rar.part1`–`part7` files each matched their GitHub Release SHA-256. The split metadata also matched its release digest and declared original size/hash. The parts were reassembled in metadata order:

- Original size: `11,761,530,964` bytes.
- Original SHA-256: `da6ed76cc5e195fd83ffea07f60d49c9255abe9b8f1a8e880bd129981788e6ad` — matched.
- 7-Zip recognized a single RAR5 archive; archive test result: `Everything is Ok`.
- Archive listing: 42 files, 12 folders; total uncompressed size `14,910,431,232` bytes. The listing includes 36 files named `00-ELITTEE_SOOCCER.cpk` through `35-ELITTEE_SOOCCER.cpk`, `DpFileList.bin`, two title-update files, `ContentCache.pkg`, an `EDIT00000000` save file, and a profile file.

The RAR was integrity-tested and listed only; its CPKs and save files have **not** been extracted or semantically audited. Filenames and archive structure alone do not prove platform, game compatibility, or player/audio mapping.

The callname ZIP passed ZIP integrity/CRC testing and has seven entries. It contains:
- `dt41_eng_all.cpk` — 672,639,756 bytes.
- `dt40_all.cpk` — 157,056,090 bytes.
- `SAVE DATA/EDIT00000000/data.bin` — 5,203,344 bytes, plus `data.inf`, `data.png`, a title file and `Tutorial.txt`.

The `bahasa_indo.zip` passed ZIP integrity testing and contains one CPK entry, `dt20_eng_x36.cpk` (445,191 bytes). The name `eng` is not treated as proof of its language content.

The 69-entry `0.zip` contains reference model/skeleton files including `body.skl`, `face.skl`, `facial.fmdl`, hands, arms and thigh models. It remains strictly technical-reference-only. The PES18 APK was inspected as a 67-entry ZIP container: its manifest, DEX and native libraries were inventoried, but it was not installed or executed.

Reports are attached to GitHub Actions artifact `pes2018-extra-release-assets-audit` (artifact ID `17653454800`) and `pes2018-targeted-patch-assets-audit` (artifact ID `17653557574`), each retained for 14 days from its run.

## Release manifest and workflow alignment (verified 2026-12-23)
The live `leeyx-body-v11` GitHub Release currently exposes exactly 12 files with the `.cpk` extension. The earlier `dt43_bra_x36.cpk` row in this document was stale: that asset is not present in the live release and is not part of the scan set. Every listed size and SHA-256 below was read from the release asset metadata.

- Branch: `KeeyX-Update`
- Workflow correction commit: `3fcd5c4b2614962ecc6d1e1400a19974b8565c93`
- Push trigger: `KeeyX-Update` only.
- `small` mode remains the four-CPK quick scan (dt32–dt35).
- `all` mode and push-triggered full scan now include exactly the 12 CPK files listed above.
- No Android production source or assets were changed by this workflow correction.

## Run #101 — full 12-CPK scan results (2026-12-23)
The push-triggered run on commit `3fcd5c4b2614962ecc6d1e1400a19974b8565c93` completed successfully. The inventory step scanned the exact 12 CPK files above, then produced and uploaded artifact `pes2018-cpk-inventory` (artifact ID `17652382549`, 3,128,525,858 bytes). The Python body-candidate test suite in that run passed all 6 tests.

### dt36 nested scan
- Top-level CPK directory inventory: 1,674 entries; the filename-based body-candidate matcher found 0 candidates in dt36.
- Bounded nested-container sample: 1,670 samples, all 1,670 with valid headers and TOC tables.
- Nested WESYS decode: 14,508 files decoded, 0 failed.
- Model-header inventory: 3,147 model files.
- Structural probe: 3,135 validated; 12 rejected or unsupported.
- Follow-on structural/hair diagnostic probe: 1,668 files seen, 0 errors.

These are strong discovery and file-structure results, not evidence that dt36 contains a production-ready torso. The current body-candidate ranker found 0 torso candidates. Across extracted body-candidate models, 11 model headers were found (10 validated, 1 rejected/unsupported); the summary reported 844 raw-extracted candidates and 0 structurally validated candidates. Therefore torso geometry, its material binding, skin weights and rig correspondence remain unresolved.

### Existing skeleton/face correspondence cross-check
- `body.skl`: 76 bones; GLB export remains explicitly unapproved.
- `facebonepoint.bin`: 31 names were observed to correspond with facial-model names, but facebonepoint record semantics remain unverified.
- Facebonepoint/mesh cross-check reported 3 candidate blocks; this is investigative evidence, not proof of a complete skinned face/player.

The successful workflow artifact is available for 14 days from the run. Its uploaded ZIP is large (about 3.13 GB), so detailed JSON report review is still a separate step; the run log confirms the counters listed above.

## Known evidence boundary
Earlier PHASE279 extension inventory covered only dt32–dt35 and explicitly did not prove animation absence. It identified dt36 as unscanned for that inventory. Earlier PHASE250 validated the body skeleton structure (76 unique bones, valid acyclic parent graph), but explicitly did not approve production integration: transform semantics, inverse-bind matrices, matching mesh skin weights, player identity mapping, and runtime animation compatibility remain unverified.

## Next validation
1. Audit the callname-patch `dt41_eng_all.cpk` against the base release bank, including complete ACB/AWB cue mapping and cue-name differences.
2. Inventory the callname-patch `dt40_all.cpk` and the nested `bahasa_indo.zip` `dt20_eng_x36.cpk`; inspect bounded decoded strings before identifying their role.
3. Inspect `EDIT00000000/data.bin` and determine whether it contains a verifiable PES18 player-ID/name crosswalk; do not infer identity from arbitrary numeric values.
4. Continue searching for matching body mesh + skeleton + weights from one asset family.
5. Decode candidate animation payloads and validate pose deformation.
6. Only after those checks, generate and validate a GLB test asset; do not replace any Android production assets before approval.

## Status
Coverage scope correction committed to the working branch: Brazil CPK intentionally excluded. The 12-CPK inventory run #101 completed successfully and its evidence is summarized above. The additional-archive integrity/container inventory completed successfully. Semantic inspection of the nested callname CPKs, language CPK, save data and APK remains separate work; `0.zip` remains reference-only. Runtime animation validation is still pending. This phase does not claim a working animated player or completed 3D match engine.

## Strict CPK directory-schema re-audit — 2026-12-24

The earlier batch counter treated a readable table named `CpkTocInfoEx` as a parsed directory, even when required file-directory column names had not resolved. The parser/report gate was tightened: a package is counted as `parsed` only when a TOC table contains the required `FileName`, `FileOffset`, `FileSize`, and `ExtractSize` columns and at least one non-empty filename row. A readable packet or table name alone is no longer sufficient.

### Verified run and result

- Audit run: [51555050090](https://github.com/keeyx666/Native-Project/actions/runs/51555050090)
- Tested code commit: `32ea46ea4b70bcb402a032545f1c8489195f8cb2`
- Artifact: `pes2018-extra-release-assets-audit`, artifact ID `17755853362`
- Artifact size: 183,192,767 bytes
- Artifact SHA-256: `a7389b8c9510a9323ef5b700d79ded9915e94751697102d0037d9b1ebf5ce1e5`
- All 16 workflow steps completed successfully. Here SUCCESS means the archive-integrity gates and downstream audit steps passed; inner CPK coverage remains explicitly partial.

| Metric | Result |
|---|---:|
| CPK members expected/listed | 36 / 36 |
| Outer RAR-member extraction size + CRC verified | 36 / 36 |
| STFS wrappers validated and inner CPK hashes verified | 36 / 36 |
| Inner CPK directory schemas parsed | 16 |
| Inner CPK directory schemas partial | 19 |
| Inner CPK inventory failed | 1 |
| Batch `audit_status` | `partial` |
| DpFileList active entries matched one-to-one to the 36 packages | 36 / 36 |
| Missing DpFileList names, extra packages, duplicate DpFileList names | 0 / 0 / 0 |

The 16 usable directory inventories are CPK indices 00, 04, 10, 11, 12, 14, 15, 19, 20, 21, 25, 26, 27, 28, 32, and 34. Fifteen are `CpkMode=3`; index 04 is `CpkMode=1`.

### Three mode-3 TOCs with unresolved leading column-name offsets

CPK indices 01, 13, and 24 all expose a readable `CpkTocInfoEx` table and a readable string pool containing the expected names, but their first three 5-byte column descriptors do not resolve the name offsets:

```text
5a70000014
5a7d00001c
54814cc660
```

The remaining descriptors line up with the valid mode-3 `CpkTocInfoEx` schema. In particular, the descriptors for `ExtractSize`, `FileOffset`, `ID`, `UserString`, and `CRC` are readable. The table's descriptor region is 44 bytes because the `UserString` column carries a 4-byte schema/default value in addition to the eight 5-byte descriptors; this is not evidence of a 3-byte padding variant.

The same three raw leading descriptors recur in all three packages. Do not assign the three unresolved fields by their apparent order alone and do not use the readable string pool as proof of the offsets.

### Sixteen mode-5 TOCs form a separate unresolved family

CPK indices 02, 05–09, 16–18, 22–23, 29–31, 33, and 35 have `CpkMode=5`. Their TOC packet tag bytes do not equal the literal `TOC ` tag, but the bounded payload at the declared TOC location begins with `@UTF` and names a `CpkTocInfoEx` table. The current reader can safely capture the UTF layout diagnostics using the CPK header's declared `TocSize`, but the TOC schema is not resolved.

All 16 share this exact 44-byte descriptor-region value:

```text
5af405d0045a302c750c542feb9f245468ffe72e560ecd372a54ec18d0452a70000048000000005400000053
```

Their associated `CpkExtendId` ITOC tables have two 5-byte descriptors with raw bytes `5af405d004` and `5a302c750c`; both names remain unresolved under the standard UTF schema. Their `CpkEtocInfo` and `CpkGtocInfo` tables are independently readable. This is a consistent mode-5 family signature, not proof of the encryption/obfuscation algorithm or of the meaning of the unresolved columns.

CPK index 03 is a separate failure: its STFS wrapper and inner CPK hash passed, but the CPK-header packet failed the current CRI UTF parser. It remains `failed`, not a confirmed corrupt or unusable game archive.

### Format-reference cross-check and interpretation boundary

The standard CRI UTF readers in [vgmstream's `cri_utf.c`](https://github.com/vgmstream/vgmstream/blob/master/src/util/cri_utf.c) and [CriPakTools](https://github.com/esperknight/CriPakTools/blob/master/CriPakTools/CPK.cs) read each column as one flag/type byte followed by a big-endian 32-bit string offset. This supports retaining the existing 5-byte descriptor baseline; it does not explain the PES18 unresolved name offsets.

The [PyCriCodecs CPK notes](https://github-wiki-see.page/m/Youjose/CriCodecs/wiki/Docs-and-Thoughts) document observed CPK modes 0–3 and explicitly leave modes 4/5 as unconfirmed in that implementation. This is a limit of that reference's observations, not proof that mode 5 is invalid.

The independent [cpk-runtime UTF implementation](https://github.com/BogdanLask/cpk-runtime) documents an optional LCG-XOR transformation applied to an entire UTF table when the initial `@UTF` magic is absent. The current mode-5 payload samples already begin with `@UTF`, so that exact whole-table fallback does not, by itself, explain the observed descriptor bytes. No alternate transform or field reinterpretation is enabled from this evidence.

### Status and next action

- Outer package integrity and the DpFileList-to-STFS package join are complete and verified.
- Strict inner-directory coverage is 16/36; the batch is correctly labelled `partial`.
- CPK 01/13/24 and the 16 mode-5 packages remain unresolved at the TOC schema/descriptor layer.
- CPK 03 remains a separate CPK-header UTF failure.
- No player IDs, attributes, assignments, or statistics are inferred from these directory tables.
- Keep the 5-byte UTF descriptor parser unchanged. The next investigation should compare raw schema and ITOC payload bytes from a bounded sample of one mode-3 unresolved CPK and one mode-5 CPK against a known-good mode-3 CPK, with any candidate transform evaluated on complete synthetic fixtures before it is considered for production parsing.

## Mode-5 zero-flag descriptor marker — direct byte match to CriPakTools (2026-12-24)

A further byte-level comparison isolates the old CriPakTools zero-flag rule in the 16 mode-5 TOCs. In the shared 44-byte descriptor region, the final column bytes are:

```text
offset 35..43: 00 00 00 00 54 00 00 00 53
                ^  ^^^^^^^^^  ^  ^^^^^^^^^
                |   skip 3    |  BE32 name offset 0x53
                zero marker   replacement flag 0x54
```

The reference implementation's `UTF.ReadUTF` loop in [CriPakTools/CPK.cs](https://github.com/esperknight/CriPakTools/blob/master/CriPakTools/CPK.cs) reads one flag byte; when it is `0x00`, it seeks forward three bytes and reads the replacement flag before consuming the following 32-bit name offset. Applying that exact documented code path to the observed bytes gives replacement flag `0x54` and name offset `0x00000053`, which points to the `CRC` string in this mode-5 TOC string pool.

This confirms the **presence of the three-byte skip signature at the final mode-5 column** in all 16 packages sharing this descriptor-region signature. It is no longer merely a synthetic-fixture hypothesis. The diagnostic probe now records this raw signature as `zero_flag_skip3_candidates`, while explicitly labelling it `diagnostic_candidate_only_not_applied`.

The match does **not** resolve the full mode-5 TOC schema:

- The first six 32-bit name-offset fields remain outside the string-pool bounds (for example `F405D004`, `302C750C`, and `2FEB9F24`).
- The seventh column begins with flag `0x2A` (storage nibble `0x20`, type string); its following four bytes are `70000048`, also outside the string-pool bounds. Its semantics/value remain unresolved.
- Only the final zero-marker/replacement-flag/name-offset tuple is aligned by the CriPakTools rule.

Therefore no production skip-three interpretation has been enabled. A generic “if any flag is zero, skip three bytes” parser change would be unsafe without first understanding the preceding column layout and confirming behavior across every mode-5 table type (including `CpkExtendId`). The new regression uses the exact 44-byte signature, asserts the candidate offsets, and asserts that the current parser still rejects the unresolved table.

The three mode-3 TOCs at indices 01, 13, and 24 remain a separate failure family: they do not contain this final zero-flag marker; their first three fixed five-byte descriptor name offsets are unresolved while the later five descriptors align normally.

### Mode-5 ITOC cross-check — why the sentinel cannot be applied globally

The same mode-5 sample's independently parsed metadata packets provide a useful negative control:

- `CpkEtocInfo` resolves as two ordinary 5-byte descriptors (`UpdateDateTime`, `LocalDir`).
- `CpkGtocInfo` resolves as six ordinary 5-byte descriptors (`Glink`, `Flink`, `Attr`, `Gdata`, `Fdata`, `AttrData`).
- `CpkExtendId` resolves as a two-column table with descriptor bytes `5af405d004` and `5a302c750c`. Both name offsets remain outside the string-pool bounds under the ordinary layout. Neither descriptor starts with the zero-flag / three-byte-skip marker.

Thus, the final TOC sentinel is a local descriptor-level match, not a mode-wide decoding rule. Applying CriPakTools' skip-three branch to every descriptor in mode 5 would not explain the two unresolved `CpkExtendId` descriptors and could shift their schema incorrectly. Preserve the raw packet bytes and keep the parser's general five-byte path unchanged until the complete mode-5 schema is independently established.

### Scope of the 36-package update archive — database candidate result

The strict-schema report also helps separate this patch archive from a PES18 master-database source. Across the 16 CPKs with usable directory schemas, the filename/path classifier found **zero** candidates for the known player/team database set (`Player.bin`, `Team.bin`, `PlayerAssignment.bin`, `Coach.bin`, related PESDB tables, and `PlayerAppearance.bin`). This means only that none of those names appeared in the 16 directories that were actually resolved; the 19 partial packages remain unclassified internally and cannot be treated as proof of absence.

The successfully inventoried directories are consistent with an update/resource pack rather than a roster database: audio ACB/AWB files, PNG icons, stadium/pitch material and texture assets, uniform textures, and broader model/material/texture/animation resources. For example, CPK index 19 exposes 1,073 entries (156 `.bin`, 915 `.dds`, one `.rar`); its `.bin` entries are team-uniform sidecars such as `*_realUni.bin`, not the PESDB player tables. CPK index 21 exposes 2,497 mostly visual/model assets, while index 32 exposes stadium/audi-area visual assets.

**Consequence:** continue to use this archive for patch asset, callname, model, material, and texture investigations. Do not expect it to supply the missing player attributes or team assignment tables. The next database-source search must target verified base PES18 database CPKs / known PESDB paths separately, with exact CPK hash and TOC validation before extraction.
