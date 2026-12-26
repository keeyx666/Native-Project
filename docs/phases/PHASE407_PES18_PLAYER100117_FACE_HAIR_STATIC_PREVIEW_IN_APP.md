> **KeeyX-Final port note:** this historical report describes the original KeeyX-Update screen route. That screen/navigation change was intentionally not imported into KeeyX-Final; only its asset evidence and metadata are retained here. No preview button or new screen was added.\n\n# PHASE407 — PES18 Player 100117 FACE+HAIR static preview into native Filament

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Update`  
Scope: one identity-scoped FACE+HAIR preview and its native file-open path; no roster or live animation promotion.

## Delivered

The actual Xbox 360 source models for Player Appearance ID `100117` were decoded, parsed, and exported into a binary glTF 2.0 preview:

- `face_high_x360.model`: 4 meshes, 2,178 vertices, 3,998 triangles.
- `hair_high_x360.model`: 3 meshes, 1,877 vertices, 2,248 triangles.
- Combined output: 7 meshes, 4,055 vertices, 6,246 triangles.
- Source diffuse maps embedded: `face.dds` DXT1 (512×512) and `hair_parts_col.dds` DXT5 (256×1024).
- Output: `pes18-player-100117-face-hair-static-preview.glb`, 726,188 bytes.
- Output SHA-256: `743fb3013d4a36ae1ad223aabffbc99ddeea0b8d54f410e0a39f7027a86fe044`.

The export keeps the original source vertex coordinates, normals, UV0, triangle indices, mesh/material grouping, and same-player FACE/HAIR spatial placement. The GLB was reopened with independent glTF/scene readers. All seven mesh blocks, vertex/index counts, and accessor ranges were read successfully. A geometry render confirms the head, neck and hair occupy a consistent common coordinate space.

## Native app connection

The `Mod & Aset → Aset 3D` screen now offers a PES18 Player 100117 preview entry. It opens a Storage Access Framework picker and passes the selected local GLB to `KxGlbViewerActivity` / Filament `ModelViewer`.

The viewer accepts only a `content://` document URI for this path, validates the GLB magic, and enforces a 128 MiB read cap. The file remains user-selected; no external path is silently trusted.

The GLB is a separate preview download, not bundled into the APK. Download the exact output file and select it from that screen.

## Anchor discrepancy retained, not patched

The player 100117 `facebonepoint.bin` cheek anchors were compared with the FACE v19 inverse-reference translation and original mesh topology:

- `skf_cheek_l`: the matrix translation matches mesh vertex 857 within approximately 1.05e-7 m. The FACEBONEPOINT A/C streams both contain 858, which is 9.423 mm away. Vertices 857 and 858 are actual neighbors in the original mesh and share two triangles. Vertex 858 also has a different cheek weight (0.285 versus 0.1455 at 857).
- `skf_cheek_r`: the matrix translation matches vertex 135 within approximately 1.86e-8 m. Stream A contains 134; stream C contains 135. Vertex 134 is 10.399 mm from the matrix translation.

No stream A/C semantics were inferred and no vertex index was rewritten. The discrepancy is preserved in the evidence; nearest-pivot proximity is not treated as proof of runtime anchor semantics.

## Explicit limitations

This is **not** a production player model:

1. Skin weights, bind matrices and bone hierarchy are not exported or evaluated in this preview GLB.
2. No GANI tracks or animation data are applied.
3. PES wrinkle/hair shader logic is approximated with diagnostic glTF PBR materials.
4. The player folder does not contain the shared eyelash and eye-occlusion textures. Those two slots remain transparent diagnostic materials rather than fabricated maps.
5. Face/hair rig-to-renderer parity, full body/boots assembly, and match-runtime animation remain unverified.

`KxGlbPlayerRegistry.resolve("100117", ...)` remains fail-closed with `individual_player_glb_not_yet_verified`; this preview does not change player identity assignment or unlock animation playback.

## Validation

- GLB header/chunk lengths: valid.
- All glTF buffer views/accessors: within binary buffer bounds.
- Independent scene loader: 7 mesh geometries opened; 4,055 vertices and 6,246 triangles.
- Native app: SAF-to-Filament preview route compiled/tested in the branch CI before promotion.
- Production registry and playback gates: remain closed.

No changes were made to `main`.
