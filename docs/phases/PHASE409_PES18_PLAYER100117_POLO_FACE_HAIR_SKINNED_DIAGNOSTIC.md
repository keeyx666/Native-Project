# PHASE409 — PES18 PlayerAppearance 100117 polo + FACE + HAIR skinned diagnostic

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Update`  
This phase supersedes the static-head-only preview and the earlier generic playersuit (formal suit) diagnostic as the current native preview target. It remains diagnostic, not a production player assignment.

## Output

- GLB: `pes18-player-100117-polo-face-hair-skinned-diagnostic.glb`
- Bytes: 1,323,956
- SHA-256: `aa1afe882b696fef259d084e64c2625260dd8455fd9d52a44393f8c3811a84c4`
- 8 meshes, 8,002 vertices, 11,897 triangles
- 74 bone/helper nodes
- 3 independent skin palettes (polo body 38, FACE 38, HAIR 6)
- Diffuse textures embedded: polo shirt, face, and hair parts
- Native preview entry: `Mod & Aset → Aset 3D → PES 2018 Player 100117`

The GLB was reopened with an independent glTF scene reader. All eight meshes and all material indices (0–7) resolve. No guessed material object references are used.

## Exact source assets and provenance

### Generic polo/body candidate (DT32)

- CPK: `dt32_x36.cpk`
- CPK bytes: 267,567,962
- CPK SHA-256: `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`
- MODEL path: `common/character1/model/character/parts/polo_shirt/polo_shirt.model`
- Decoded MODEL SHA-256: `c1f7e680dddaa4a4f9c97835e991aa30bcc27780e4bfbc751252d3c867be8c75`
- MODEL v19: 38 palette bones, 1 mesh, 3,947 vertices, 5,651 triangles
- Diffuse: `polo_shirt_c.dds`, DXT1, 1024×1024, SHA-256 `6d5289a0dc7f3fcf2ca77e554c55ac21b2584365e37e0ec0400f9ac9a992558b`

This is a generic PES18 polo body/outfit candidate. It is **not proven to be the identity-specific body geometry for PlayerAppearance 100117** and is **not a mapped match kit**.

### FACE 100117 (DT36)

- CPK: `dt36_x36.cpk`, SHA-256 `182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347`
- Path: `common/character0/model/character/face/real/100117/face_high_x360.model`
- Wrapper SHA-256: `c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29`
- Decoded MODEL SHA-256: `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7`
- 38 bones, 4 meshes, 2,178 vertices, 3,998 triangles
- Diffuse: `face.dds`, DXT1, 512×512, SHA-256 `53247f035ecb6a61cc367d3723173a3bc30f5113ab2457e201fdd01cd3a74c9e`

### HAIR 100117 (DT36)

- Path: `common/character0/model/character/face/real/100117/hair_high_x360.model`
- Wrapper SHA-256: `9e090d732712a67c59295e2959afc7df0ae926de9a241708a9669f680aa678c4`
- Decoded MODEL SHA-256: `8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d`
- 6 bones, 3 meshes, 1,877 vertices, 2,248 triangles
- Diffuse: `hair_parts_col.dds`, DXT5, 1024×256, SHA-256 `cca532654c1bd901a9e7139e3c216e7294eaead746d257f60147842912da01e9`

The hair source has one four-vertex/two-triangle mesh with no skin weights. It remains static; the exporter does not invent weights.

## Rig construction and numeric checks

- Core parent map: PES18 render-parent format-family candidate; source hierarchy remains a candidate until confirmed against retail runtime.
- Shared BODY/POLO/FACE transforms are taken from same-name `body.skl` records only where the inverse-reference crosswalk is within the declared tolerance.
- Two polo helper-bone matrices, `dsk_deltoid_l/r`, differ materially from the same-name body.skl records (approximately 0.40646); the original MODEL matrices are preserved rather than overwritten.
- Parent recomposition maximum absolute error: `6.661338147750939e-16`.
- CPU rest-pose maximum vertex drift: polo body `3.234535166041219e-6`; FACE `1.07574626618534e-5`; HAIR `4.0300070979224604e-5`.

These are structural and algebraic candidate checks. They are not a captured PES18 renderer pose or proof of animated runtime deformation.

## Native app path

The current Java preview helper and Aset 3D screen reference this output filename and SHA. The app opens a user-selected local GLB via Android Storage Access Framework and the existing Filament `KxGlbViewerActivity`. The GLB is a separate downloadable file and is not embedded in APK.

## Still closed — do not promote as match-ready

1. Identity-specific body geometry for 100117 is not proven; current polo body is generic.
2. Team kit texture/material slot mapping is not resolved; current Polo diffuse is source-native but not a real team's match kit.
3. Polo normal/specular/roughness and PES material/shader channel parity are not converted.
4. Boots, socks, shorts/trousers, goalkeeper parts and kit-specific accessories are not paired into a verified complete match outfit.
5. Retail FACE/HAIR renderer parent, coordinate and bind parity is not independently demonstrated.
6. The 181-clip GANI → FRIG → ASK group/channel crosswalk exists (PHASE406), but animation key quaternion convention, rest-relative delta semantics, interpolation/timing, and actual vertex deformation have not yet been validated in Filament.
7. No physical Android device validation has been completed for this player preview.
8. `KxGlbPlayerRegistry.resolve("100117", ...)` remains fail-closed; no production player assignment is enabled.

## Next technical gates

Use the extracted uniform source pack to map actual team kit atlas/texture names to uniform configuration and UV/material slots, then assemble shirt, shorts, legs, socks and boots under the same verified body rig. In parallel, validate one simple FACE clip (eyelid blink) from raw GANI/FRIG/ASK all the way to a deformed 100117 FACE vertex set; no other GANI clips should be enabled until that first end-to-end check passes.

No changes were made to `main`.
