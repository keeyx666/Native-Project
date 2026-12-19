# Phase 159 — Direct Inspection of New Body Global Model v11

## Source inspected
- User-uploaded file: `New.Body.Global.Model.v11.zip`
- ZIP integrity: readable by Python's ZIP reader
- Compressed size: 62,480,376 bytes
- File entries: 163 non-directory entries
- Uncompressed payload: approximately 71.89 MiB

## Inventory from the actual uploaded archive

| Extension / type | Count |
|---|---:|
| FMDL | 127 |
| FTEX | 17 |
| SKL | 7 |
| FPK | 1 |
| FPKD | 1 |
| CPK | 1 |
| XML | 1 |
| BIN | 1 |
| DDS | 1 |
| PNG | 2 |
| BMP | 1 |
| TXT | 1 |
| URL | 2 |

The character package XML `common_package.fpk.xml` lists the common character components and skeletons. The character common directory includes body/face/hand skeleton files and modular meshes such as arms, facial, eyes, mouth, neck, hands, inner shirt, pants, socks, tights, and related accessories. The archive also contains character texture payloads under `sourceimages/#windx11`.

## What this confirms
- This is a PES character asset package, not a ready-to-load GLB.
- It contains substantially more source structure than the previously bundled static GLB references.
- There are candidate source meshes, embedded FMDL skin channels/bone data (as previously established by the Phase 147 parser audit), external SKL files, and FTEX texture files.
- The package has enough source ingredients to continue a controlled conversion proof.

## Conversion status and blockers
- No complete player GLB has been exported from this uploaded archive in this phase.
- No external SKL joint order, hierarchy transforms, bind pose, or inverse-bind matrices have been verified for glTF.
- FTEX pixel decoding and exact shader/material translation are not verified.
- The existing `fmdl_static_glb_export.py` is explicitly static-geometry-only and omits skinning, materials, and textures. It must not be used as a final player exporter.
- No model from this archive has been added to Android app assets or assigned to a player.
- No APK build or device render test was run.

## Next controlled conversion gate
1. Choose one representative body/face component and trace its FMDL material references to the exact FTEX resources.
2. Decode one FTEX texture with a verified format parser and validate the result visually.
3. Decode the matching skeleton record order and transforms against the FMDL embedded bone table.
4. Export one skinned GLB with correct joint indices, weights, inverse bind matrices, UVs, normals, and material textures.
5. Validate the GLB independently, then open it with KeeyX Filament.
6. Only after the test passes, connect it to the player appearance screen. Preserve internal player IDs, PESDB card IDs, and `.Xsave`.

## Performance decision
Do not bundle the complete source archive or raw CPK/FPK payloads into the base APK. Convert only validated runtime assets, optimize textures/meshes, and keep optional model packs separate from the initial install where possible.
