# PHASE348 — Combined PES Render-Parent Diagnostic GLB

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: PHASE347 branch  
Input archive: `New.Body.Global.Model.v11.zip`  
Input mesh: `common/arm.fmdl`  
Bind skeleton: exact PES21 `common/body.skl`

## Objective

Build a more complete diagnostic GLB using the union of compatible body render-parent declarations from the original PES-FMDL-Blender Python table and the modern Rust render-parent table. Keep the output diagnostic-only.

## 1. Combined hierarchy source

The table cross-check from PHASE347 established:

- Python `PesSkeletonData.py`: 84 body names with explicit render metadata.
- Rust `render_parents.rs`: 67 body names with explicit render metadata.
- Shared names: 65, with zero parent conflicts.
- Union: 86 body names; 85 parent edges plus the explicit `dsk_hip` root.
- Every referenced parent exists in the exact 175-bone PES21 `body.skl`.

The merged candidate uses the union of these declarations. It does not use SKL-parent fallback. Names outside the union are explicit roots in this diagnostic hierarchy.

## 2. Four skin-helper links now explicit

| Bone | Parent |
|---|---|
| `dsk_upperarm_skin_t_l` | `sk_upperarm_l` |
| `dsk_upperarm_skin_l` | `dsk_upperarm_skin_t_l` |
| `dsk_upperarm_skin_t_r` | `sk_upperarm_r` |
| `dsk_upperarm_skin_r` | `dsk_upperarm_skin_t_r` |

The previous PHASE344 candidate treated these as roots because the modern Rust table omitted them. This candidate uses the explicit `renderParent` rows from the legacy Python source.

## 3. Generated diagnostic artifact

<badge color="warning">Diagnostic only — not release approved</badge>

- File: `KeeyX_Body_Global_Model_v11_arm_PES21_MERGED_RENDERPARENT_DIAGNOSTIC.glb`
- Size: **234,928 bytes**.
- SHA-256: `efdf676f771683f600910a9406ed4667dc7b84f58a185416a1201ae2c567babd`.
- Audit: `KeeyX_Body_Global_Model_v11_arm_PES21_MERGED_RENDERPARENT_DIAGNOSTIC.json`.
- Builder: `build_diagnostic.py`.

## 4. Structural validation

| Check | Result |
|---|---:|
| GLB version | 2.0 |
| Skin joints | 175 |
| Scene nodes | 177 |
| Explicit render-parent edges | 85 |
| Render roots | 90 |
| ARM vertices | 1,690 |
| Triangles | 3,146 |
| Face indices | 9,438 |
| Active weighted bones | 18 |
| All source vertex weight sums | 255 |
| Hierarchy cycles | 0 |
| Missing parent references | 0 |

The GLB header, JSON chunk, skin joint list, and mesh primitive were parsed. Trimesh loaded one geometry and reported bounds matching the source FMDL. All four skin-helper parent links were independently read back from the generated GLB and matched the source declarations.

## 5. Skinning tests and limitations

- CPU rest-pose maximum absolute error: (6.41 	imes 10^{-8}) source units.
- This is algebraic construction only: inverse-bind matrices are derived from the same SKL world matrices used in the test, so it is not independent validation.
- Synthetic left-forearm translation moved 1,351 vertices; maximum displacement was 0.000588 source units.
- This is a synthetic smoke test, not a known PES21 animation pose.
- No game runtime or independently captured PES21 pose was tested.
- No independent validation of axis/handedness or glTF matrix composition was performed.

## 6. Material status

The original ARM FMDL references three TGA textures; none is included in the uploaded archive. The candidate therefore uses a neutral placeholder material and is not visually final.

## 7. Release decision

**`DIAGNOSTIC_ONLY_NOT_RELEASE_APPROVED`.**

The combined table is the best-supported diagnostic render hierarchy found so far, but its Python component is PES2019 community metadata and the Rust table is a community transcription. Neither is a runtime trace from the exact PES21 Body v11 package. The model must not be assigned to players or integrated into Android runtime until an independent PES21 pose/runtime check and texture restoration are complete.

## Project impact

- Original archive and source members unchanged.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- The new GLB is a separate diagnostic candidate; PHASE344 remains historical.
- The release gate remains fail-closed.

## References

- PHASE347: original PES render-parent table recovery.
- Exact PES21 body SKL identity: PHASE340.
- FMDL source inventory and weights: PHASE338/345/346.
- Python render-parent source: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/PesSkeletonData.py
- Modern Rust render-parent source: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/render_parents.rs
- Modern converter's separate fold table: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/fold.rs
