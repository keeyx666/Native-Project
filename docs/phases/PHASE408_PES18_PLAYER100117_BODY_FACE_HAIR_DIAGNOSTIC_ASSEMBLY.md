> **KeeyX-Final port note:** the original KeeyX-Update screen route is not part of this selective port. KeeyX-Final retains the diagnostic assembly metadata only; no screen/navigation changes or binary GLB bundling were made.\n\n# PHASE408 — PES18 Player 100117 body + FACE + HAIR diagnostic assembly

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Update`  
Scope: source-coordinate diagnostic assembly and native Filament file-open route. No production identity or animation promotion.

## Output

Combined binary glTF 2.0:

- File: `pes18-player-100117-body-face-hair-diagnostic-assembly.glb`
- Bytes: 1,190,204
- SHA-256: `3cae8e5c100cdb20b6aeb45b9931385f96b211bdbcf08162d3a8be7afea9f837`
- Meshes: 8 (1 body playersuit + 7 FACE/HAIR)
- Vertices: 10,821
- Triangles: 17,094
- Nodes: 59
- Skins: 1 (body diagnostic 51-joint subset)

## Source pairing

### Body playersuit

- CPK: `dt32_x36.cpk`
- SHA-256: `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`
- MODEL: `common/character1/model/character/parts/playersuit/playersuit.model`
- Decoded MODEL SHA-256: `91c663058de8a7b1dd9816fdd3ae3944c6265684aa857bcd3098e8ff8110d39c`
- Skeleton: `common/character1/model/character/body/body.skl`
- Decoded SKL SHA-256: `e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a`
- Geometry: 6,766 vertices, 10,848 triangles.
- Skin palette: 51 joints, all exact names and ancestor chains resolve in the 76-record body.skl.
- CPU rest-pose diagnostic: maximum vertex error `4.440892098500626e-16`; parent-composed global bind error `3.3306690738754696e-16`.

The body source is a generic PES18 X360 playersuit MODEL, not proven to be identity-specific geometry for player appearance 100117. It is used as the body/clothing geometry candidate, not as a confirmed player-specific body assignment.

### FACE + HAIR

- Platform source: PES18 X360 `dt36_x36.cpk`.
- Player Appearance directory: `100117`.
- FACE decoded MODEL SHA-256: `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7`.
- HAIR decoded MODEL SHA-256: `8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d`.
- FACE: 4 meshes, 2,178 vertices, 3,998 triangles.
- HAIR: 3 meshes, 1,877 vertices, 2,248 triangles.

## Assembly method and visual result

The body diagnostic GLB and the static FACE+HAIR GLB were merged at the GLB buffer/accessor/material/node level. Original vertex coordinates and source mesh buffers were retained. No guessed scale, rotation, translation, head-parent link, or synthesized helper-bone transform was inserted.

The 7 FACE/HAIR meshes are independent scene roots using the same source coordinate basis as the body candidate. Independent scene rendering shows the head/neck/hair overlay aligning with the playersuit body at the neck and shoulder region. The combined scene loads as 8 separate mesh geometries in an independent glTF reader.

The native `Mod & Aset → Aset 3D → PES 2018 Player 100117` preview route points to this combined diagnostic filename and opens a user-selected local GLB with the Filament viewer.

## Explicit gates still closed

1. The generic playersuit has not been proven as the 100117-specific body geometry.
2. FACE/HAIR are still static. They do not use the body's `sk_head` transform or the face FRIG/GANI graph at runtime.
3. The body 51-joint GLB is an algebraically validated diagnostic subset, not an independently captured PES18 runtime pose.
4. No face/head parent binding, cheek-anchor A/C stream semantics, GANI transform composition, or posed deformation parity is approved.
5. Original Basic_CNSR body shader and DDS maps have not been converted to the GLB material.
6. Boots/accessories have not been paired and validated.
7. No production player-registry assignment is enabled.

Do not promote the assembly into the roster or claim match-ready animation. `KxGlbPlayerRegistry.resolve("100117", ...)` remains fail-closed.

## Next required integration stage

Bind the FACE/HAIR hierarchy to the body's actual `sk_head` coordinate space using independently verified rest transforms, then validate one real blink/jaw GANI clip over all source frames. Do not enable playback until the full face skin and mesh-boundary checks pass. After that, pair the correct body/boots/material assets and validate on the Android Filament renderer.

No changes were made to `main`.
