# PHASE334 — DT CPK FACE v19 Hybrid Skinned GLB Trial

Date: 2026-12-20  
Branch: `main`  
FACE workflow: [Run #77](https://github.com/keeyx666/Native-Project/actions/runs/50580697847)  
Native unit tests: [Run #745](https://github.com/keeyx666/Native-Project/actions/runs/50580697956)

## Output

GitHub Actions artifact: `keeyx-face-hybrid-glb-trial`  
Artifact ID: `17347726227`  
File: `face-hybrid-player-3214-trial.glb`  
Size: 370,860 bytes  
Sample: CPK 068 / player 3214

The GLB was downloaded and independently opened with a glTF-capable scene loader. The GLB header, JSON/BIN chunks, buffer-view/accessor bounds, four mesh primitives, and 45-joint skin references passed structural checks.

## Mesh inventory

| Mesh | Vertices | Triangles | Material |
|---|---:|---:|---|
| 0 | 1,374 | 2,690 | `face_phong` |
| 1 | 134 | 104 | `eyelash_mat` |
| 2 | 40 | 46 | `eyeocclusion_lambert` |
| 3 | 630 | 1,158 | `head_phong` |
| **Total** | **2,178** | **3,998** | 4 material slots |

The GLB contains 45 joints: 40 FACE v19 bones and five support/helper nodes. Mesh-local four-lane indices are remapped through each source bone group to the shared glTF skin joint list. Source vertex positions, normals, UV0 where present, triangle indices, and weights are retained in the export.

## Texture handling

- The source `face.dds` DXT1 diffuse map was decoded and embedded as PNG.
- `face_normal.dds` was not embedded because its available WESYS stream fails strict zlib validation.
- Eyelash and eye-occlusion texture paths refer to external shared assets not present in this sample folder; no substitute texture was invented.
- Materials for those two auxiliary meshes remain without their source texture maps.

## Validation

- FACE hybrid hierarchy structural tests: 6/6 passed.
- CPU rest-pose consistency: two complete samples passed.
- Maximum weighted rest-pose vertex drift: `4.410836602630752e-07`, below the `1e-5` gate.
- GLB contains four mesh primitives and a 45-joint skin.
- GLB header and binary chunk lengths match the file.
- All accessor buffer ranges are in bounds.
- Scene loader opened all four meshes.
- Native unit tests Run #745: success.
- FACE CPK workflow Run #77: success.

## Limitations and release gate

This is a **trial GLB**, not a production-ready face asset. It is the first skinned export from the hybrid candidate and has not yet passed a full visual review in the target renderer or a posed-animation deformation comparison.

The two eye helper nodes use translation-only reference positions with identity rotation because the FACE MODEL does not carry their own matrices. The missing normal, eyelash, and eye-occlusion textures also prevent a final material match.

## Next steps

1. Locate and strictly validate the exact shared eyelash and eye-occlusion textures.
2. Resolve the source of the FACE normal map without altering or truncating WESYS data.
3. Compare the GLB rest pose against a known PES2018 visual reference.
4. Run controlled facial pose/deformation checks, especially eyelids, jaw, lips, and cheeks.
5. Only after those checks, promote the trial to a production FACE asset and integrate it into KeeyX.

No original CPK, MODEL, SKL, DIF, mesh, or texture source bytes were modified. No Android runtime integration was made in this phase.
