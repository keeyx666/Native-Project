# PHASE344 — PES21 ARM Render-Parent Diagnostic GLB

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` at `f4ab3dad4a4c07d271fb50035f525308be2c1161`  
Input archive: `New.Body.Global.Model.v11.zip`  
Input model: `common/arm.fmdl`  
Bind source: exact PES21 `common/body.skl`

## Objective

Generate a new diagnostic GLB using the now-verified PES21 bind source and a separately identified community render-parent candidate. Do not treat the output as production-ready or alter the Android runtime.

## Candidate provenance

- Original ZIP SHA-256: `177d7350c27326b4b0f42c0d35ed165babb029cc16d6824985c3ed63fb6ca84a`.
- ARM FMDL SHA-256: `805fc5b9035c8614c6801668498e09208643fafc6b04eb7d7e76f6628a6248be`.
- Body SKL SHA-256: `1202802a485a728a87fbe672bc83a1bf5acbef6ef2833600d85e75880f949070`.
- Body SKL exact PES21 Git blob SHA-1: `2d3a89a8e0122e853f14dee7b3ea07b8bd066546`.
- Bind transforms: the 175 exact body.skl 3×4 records.
- Render hierarchy candidate: `the4chancup/unlimited-tool-works` `render_parents.rs` body subset.
- Every body.skl name is explicitly assigned either a table parent or a root. No SKL-parent fallback is used.
- The 4 ARM skin-helper names absent from the table are treated as roots in this candidate, not attached by guessed links.

## Generated artifact

<badge color="warning">Diagnostic only — not release approved</badge>

- File: `KeeyX_Body_Global_Model_v11_arm_PES21_RENDER_PARENT_DIAGNOSTIC.glb`
- Size: **234,580 bytes**.
- SHA-256: `e50e3c39ec7b4f51fefabd1846809d0ee100f5f1c68c208bee0adddccc1ad040`.
- Audit JSON: `KeeyX_Body_Global_Model_v11_arm_PES21_RENDER_PARENT_DIAGNOSTIC.json`.
- Build script: `build_diagnostic.py`.

## Structural results

| Check | Result |
|---|---:|
| GLB version | 2.0 |
| Skin joints | 175 |
| Scene nodes | 177 |
| Explicit render-parent edges | 67 |
| Render roots from absent table entries | 108 |
| ARM vertices | 1,690 |
| Triangles | 3,146 |
| Face indices | 9,438 |
| Source weight sums | 255 for every vertex |
| Active influence joints | 18 |
| Referenced source texture files found | 0 of 3 |

The GLB was read successfully by a separate scene parser. It reported one geometry with 1,690 vertices and 3,146 faces, and source-coordinate bounds consistent with the FMDL. This is a structural readability check only; it does not prove that the game will animate the skin correctly.

## Skinning checks and their limits

- CPU rest-pose max absolute position error: (6.41 	imes 10^{-8}) source units.
- This is **algebraic construction only**: inverse-bind matrices were computed by inverting the same SKL world matrices used in the rest-pose test. It is not independent validation.
- A synthetic translation of `sk_forearm_l` moved 1,351 vertices, with maximum displacement 0.000588 source units.
- The synthetic translation is a smoke test only, not a recorded PES21 animation pose.
- No known-pose comparison, runtime screenshot, or game-side deformation test was performed.
- No independent confirmation of glTF axis/handedness and matrix multiplication convention was obtained.

## Hierarchy limitations

The source `render_parents.rs` describes a manually transcribed shared hierarchy table, not a hierarchy field extracted from the game files. Its absent-entry rule yields 108 roots for this 175-bone body skeleton. The four active ARM skin-helper bones absent from the table are roots here. That is the inspected converter's documented behavior, but it is not an independently captured PES21 runtime hierarchy for this exact archive.

The output is useful for structural inspection and for comparing candidate hierarchy behavior. It must not be used to claim exact PES animation parity.

## Material limitation

The ARM FMDL references three TGA textures, but none of those image files is present in the uploaded archive. The candidate therefore carries a neutral PBR placeholder material. It is not a final textured body asset.

## Release decision

**`DIAGNOSTIC_ONLY_NOT_RELEASE_APPROVED`.**

Do not assign this GLB to a player, ship it in the Android app, or replace any original source asset. Keep the original archive and all original FMDL/SKL/FTEX bytes unchanged.

## Next gates

1. Obtain an independently verified PES21 ARM/shoulder render hierarchy or runtime-derived pose reference.
2. Resolve the four skin-helper attachment relationships from that evidence.
3. Validate the coordinate basis and matrix convention against a known PES21 rest pose and at least one articulated pose.
4. Restore the correct material textures from an authorized matching source package.
5. Only then prepare a release candidate and integrate it into the native Android asset pipeline.

## Project impact

- New diagnostic GLB and audit JSON generated outside the repository runtime.
- No original ZIP or source member modified.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- No release-ready model claimed.

## References

- PHASE340: exact PES21 body SKL identity.
- PHASE341/342: FMDL-to-SKL raw-value crosswalk and field-semantics corrections.
- PHASE343: PES21 template bind-source path.
- Render-parent reference: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/render_parents.rs
- FMDL importer/template behavior: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/formats/fmdl/import.rs


## PHASE345 clarification — fold targets are not render parents

The PES21 converter's `fold.rs` maps the four skin-helper names to upperarm bones, but that table is explicitly a **weight-fold target** table used when a target PES version lacks a source bone. It is not a render-parent table. Do not reinterpret those mappings as hierarchy edges.

For the exact ARM FMDL, all four skin-helper records have FMDL-subset parent index `-1`. The inspected render-parent table also has no entries for them, so PHASE344 correctly treated them as render roots under that table's documented absent-entry rule. The old pre-PHASE344 candidate's links between the skin helpers and upperarm chain are not independently justified by either source and must not be promoted.

PHASE345 records the exact weight distribution and separates three distinct concepts: FMDL subset parent, render parent, and fold/weight-transfer target.


## PHASE347/348 supersession note

The earlier 67-edge body-only subset is no longer the most complete diagnostic hierarchy candidate. PHASE347 found the original `PesSkeletonData.py` table with an explicit `Bone.renderParent` field and four explicit skin-helper parent entries. PHASE348 cross-checks this table against the modern Rust `render_parents.rs` table and builds a combined diagnostic candidate with 85 parent edges and 90 roots. The PHASE344 GLB remains a historical diagnostic artifact; use the PHASE348 candidate for the next visual/pose inspection. Neither candidate is runtime-validated or release-approved.
