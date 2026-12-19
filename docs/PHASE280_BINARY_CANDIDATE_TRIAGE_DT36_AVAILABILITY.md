# PHASE280 — Binary Candidate Triage and dt36 Availability

## Source evidence
This phase inspects the actual directory-entry rows in the locally available PES2018 CPK Inventory #44 artifact (workflow run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)), not just extension totals. The CPK release metadata was also checked for tag `leeyx-body-v11`.

## .bin triage from the four inventoried archives

| Archive | .bin entries | Observed path families / examples |
|---|---:|---|
| dt32_x36.cpk | 83 | `common/character1/model/character/face/montage/skin/Skin_1_00.bin` through related Skin_N variants; repeated sizes around 61 KB |
| dt33_x36.cpk | 3 | `BootsList.bin`, `GloveList.bin`, `BootsHighCut.bin` |
| dt34_x36.cpk | 1,795 | Mostly team uniform color/configuration paths such as `UniColor.bin`, `RefereeColor.bin`, and per-team `*_realUni.bin` files, commonly 120 bytes |
| dt35_x36.cpk | 1 | `BadgeData.bin` |

This triage suggests that the bulk of the visible .bin entries in dt34 are uniform/configuration data, not animation clips. The dt32 Skin_N files and the dt33 list files also have names and sizes consistent with non-animation data. These are filename/size observations, not payload-format proofs. No .bin in these four reports has yet been decoded and identified as a motion track.

## dt36 release asset availability
The public GitHub release `leeyx-body-v11` contains `dt36_x36.cpk`:
- Size: 1,720,875,070 bytes (about 1.72 GB decimal).
- The existing `pes2018-cpk-release-inventory.yml` workflow includes dt36 only when dispatched with `asset_set=all`; its default `small` run covers dt32 through dt35.
- The #44 artifact contains reports for dt32, dt33, dt34 and dt35 only. It contains no dt36 directory report.

## Next technical step
Run the existing CPK inventory workflow with `asset_set=all` to obtain the dt36 directory report, then triage its candidate paths and sizes before extracting any payload. Do not bulk-extract every .bin: first shortlist entries by directory, repeated size groups, wrapper/signature bytes, and cross-references. If a promising candidate is found, extract only that entry and inspect its WESYS/zlib or other container signature.

## Conclusions and limits
- The extension totals alone do not identify animation data.
- The inspected .bin path families from dt32–dt35 currently look like face-skin, list, uniform, and badge/configuration assets.
- dt36 is confirmed present in the release but has not yet been inventoried in CI #44.
- No animation container, track table, or non-bind-pose deformation has been validated.
- No Android renderer code was changed.
