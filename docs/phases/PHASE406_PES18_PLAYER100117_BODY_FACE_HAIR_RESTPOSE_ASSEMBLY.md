# PHASE406 — PES2018 Player 100117 Body + FACE + Hair Rest-Pose Assembly

Date: 26 December 2026 (Asia/Jakarta)

## Repository boundary

- Repository: `keeyx666/Native-Project`
- Work branch: `KeeyX-Claude`
- Do not modify `main`; do not move the work to another branch.
- Verified `main` SHA at the time of this phase: `bdd0a09a88b1a693df15076ee48631c45f6a3367`.
- Asset pipeline success checkpoint: `cb13e96696775b1776d9fde32b88838edd43cbce`.
- Follow-up in-app local GLB preview changes: `cd342a1c0aca72858ff889772c7a9193c998d201`.

## Source-derived assets

Pinned source files were extracted from the original PES2018 X360 CPK sources and revalidated by SHA-256 in CI.

- DT32 playersuit MODEL: `playersuit.model`, decoded SHA-256 `91c663058de8a7b1dd9816fdd3ae3944c6265684aa857bcd3098e8ff8110d39c`.
- DT32 `body.skl`: decoded SHA-256 `e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a`.
- DT36 player-folder candidate `100117/face_high_x360.model`: WESYS wrapper SHA-256 `c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29`; decoded MODEL SHA-256 `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7`.
- DT36 player-folder candidate `100117/hair_high_x360.model`: WESYS wrapper SHA-256 `9e090d732712a67c59295e2959afc7df0ae926de9a241708a9669f680aa678c4`; decoded MODEL SHA-256 `8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d`.

## Generated diagnostic GLBs

1. `playersuit-rest-pose-diagnostic.glb`
   - 6,766 vertices; 10,848 triangles.
   - Generic PES18 X360 playersuit; not identity-matched to player folder 100117.

2. `face-100117-restpose-diagnostic.glb`
   - 2,178 vertices; 3,998 triangles.
   - MODEL v19, four source geometries/meshes, 38 palette bones.
   - CPU weighted rest-pose maximum vertex displacement: `2.045685883762314e-06`; tolerance `2e-05`; PASS.

3. `hair-100117-restpose-diagnostic.glb`
   - 1,873 vertices; 2,246 triangles; six palette bones.
   - CPU weighted rest-pose maximum vertex displacement: `4.5511109706005486e-07`; tolerance `2e-05`; PASS.
   - The 4-vertex source mesh with bone IDs but no weight stream is deliberately omitted; no weights were invented.
   - Original MTL slot identities are retained in metadata. PES shaders and DDS channels are not converted.

4. `player-100117-body-face-hair-diagnostic.glb`
   - 10,817 vertices; 17,092 triangles.
   - Seven meshes and three independent skin palettes: body 51 joints, FACE 38 joints, hair 6 joints.
   - Five exact FACE/BODY named palette anchors are reused. Other face joints retain source global-bind matrices as diagnostic nodes; no unproven facial parent hierarchy is inferred.
   - GLB v2 container, mesh/node/skin/accessor references and source buffer ranges validate. The output was also loaded by trimesh.

## CI evidence

- PES18 Face-Hair Rig Correspondence Audit run `51871587545`: SUCCESS. CPK extraction, body.skl inventory, playersuit and hair export, FACE/Hair palette audit, FACE–ASK/FRIG crosswalk, Phase402 weighted rest-pose proof, FACE export, body/FACE/hair assembly, artifact upload and cleanup all succeeded.
- Native unit tests run `51871587581`: SUCCESS. JVM tests, PESDB tooling tests, debug APK compilation, cloud `.Xsave` tests, backend syntax and All Rank contract tests all succeeded.
- Artifact ID: `17881952127`, `pes18-player-100117-face-hair-rig-correspondence`.
- A verified copy was downloaded as `pes18-player-100117-body-face-hair-diagnostic.zip`.

## In-app preview integration

- Settings now exposes **Preview GLB PES 2018**.
- The SAF picker accepts a user-selected local GLB and launches the existing Filament `KxGlbViewerActivity`.
- The GLB reader is bounded at 128 MB.
- This is a visual diagnostic path only. `KxGlbPlayerRegistry` remains unchanged and does not register this candidate as an individual player.

## Open gates — do not call this a finished production player

- The body is a generic playersuit, not independently proven to belong to player 100117.
- One hair source geometry (4 vertices) has no weight stream and remains omitted.
- PES Wrinkle_Face/Wrinkle/Hair/Constant/Overlay/Basic_CNSR shader behavior, texture channel meanings, alpha rules, and DDS conversion are not yet implemented in the GLBs.
- PHASE402 confirms the MODEL v19 matrix layout and weighted rest-pose relation to the body skeleton, but ASK full 3D bind transform semantics remain open.
- The audit output reports ASK rotation encoding and GANI quaternion basis/timebase as unproven. Animation-driven face deformation has not been validated.
- No Android physical-device screenshot/render verification has been performed.

## Next exact task

Use the selected local GLB in the new Filament preview screen, visually inspect BODY–FACE–hair seams and material orientation on an Android device, then finish PES shader/DDS conversion and ASK/GANI transform semantics before any registry/player-match activation.
