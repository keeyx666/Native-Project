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
