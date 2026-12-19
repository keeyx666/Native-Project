# PHASE259 — PES Face Rig Hierarchy Evidence and X360 Subset Mapping

## Scope
Cross-check of the 11-bone X360 hair-high subset against the detailed public PES face-rig reverse-engineering notes in:
- `zocram4cc/GodotFootball/docs/re/pes-re-face-rig.md`
- `zocram4cc/GodotFootball/docs/re/pes-re-face.md`

These notes describe PES2021, including actual `face.skl`, `face_anim_skel.ask`, and `face_render_skel.ask` assets and engine observations. They are a stronger hierarchy reference than a generic render-parent table, but remain a later-version reference; they are not direct extraction of the PES2018 Xbox 360 skeleton used by the KeeyX files.

## Key findings from the PES face-rig notes
1. The documented `face.skl` contains 49 bones. Its body-shared chain is:
   `sk_chest → sk_neck → sk_head`.
2. The documented face animation/render rigs contain 31 bones. The animation rig is anchored at `skf_head`; facial bones are children of that anchor in the animation rig.
3. The face-rig notes distinguish the SKL/body hierarchy from the animation/render hierarchy. In particular, facial helper bones in `face.skl` can have no SKL parent while their animation-rig counterparts are attached below `skf_head`.
4. The documented face bind matrix for `sk_head` is row-major 3×4. Its rotation maps local x → model +Y, local y → model −Z, local z → model −X.
5. The notes explicitly recommend that a body-only rig may collapse `skf_*`, `dsk_hair`, `dsk_ear*`, `dsk_neckback`, and `dsk_scm` to `sk_head`; `dsk_clavicle_*` and `dsk_collar_*` collapse to `sk_chest`. This is a documented rendering fallback, not proof of original parent indices.

## Mapping the 11 X360 hair-high bones
| X360 bone | PES face-rig evidence | Status for X360 |
|---|---|---|
| sk_neck | body chain child of sk_chest | strong candidate; version-specific |
| sk_head | body chain child of sk_neck | strong candidate; version-specific |
| dsk_neckback | documented as head-attached helper / collapse to sk_head | candidate render attachment only |
| dsk_scm | documented as head-attached helper / collapse to sk_head | candidate render attachment only |
| skf_jaw | face animation bone under skf_head; skf_head anchored at sk_head | candidate animation hierarchy |
| skf_brow_o_l/r | face animation bones under skf_head | candidate animation hierarchy |
| skf_brow_i_l/r | face animation bones under skf_head | candidate animation hierarchy |
| skf_cheek_s_l/r | face animation bones under skf_head | candidate animation hierarchy |

The X360 subset omits `sk_chest`, `skf_head`, and `skf_glabella`. This is consistent with a reduced mesh palette/subset: parent/anchor nodes can exist in the full character or animation rig without being weighted by this mesh. It does not prove those omitted nodes should be synthesized as X360 skin joints.

## Matrix semantics refinement
The PES2021 notes give a concrete face-head bind frame and describe face bone positions relative to `sk_head`. This provides a useful candidate coordinate convention for comparison. It does not establish that the 11 X360 MODEL matrices are numerically identical in meaning or layout to PES2021 SKL matrices. The X360 matrices must still be compared against a matching-version skeleton or reference pose.

Do not:
- interpret the external render-parent table as SKL parent indices;
- attach the facial bones directly to a fabricated `skf_glabella` joint;
- convert X360 matrices to GLB inverse binds using the PES2021 convention without numerical validation;
- change production decoding or runtime assets.

## Gate status
- External PES face rig has an explicit body chain and separate face animation hierarchy: CONFIRMED by PES2021 reverse-engineering notes.
- X360 hair-high 11-bone names map into that rig: CONFIRMED by exact name overlap.
- X360 model's own parent-index table: NOT ESTABLISHED.
- PES2018 Xbox 360 matrix convention equivalence to PES2021: NOT ESTABLISHED.
- Diagnostic geometry-only preview: remains possible.
- Skinned GLB / production integration: BLOCKED pending same-version or numerical reference validation.

## Next validation
1. Compare X360 matrices for `sk_neck` and `sk_head` against a PES18 SKL reference if one can be extracted.
2. Compare the four shared neck/head-base matrices across players to the documented PES face bind-frame candidates, accounting for coordinate conversion.
3. Verify whether X360 `skf_*` matrices are in head-local or model space using decoded positions and an independently sourced bind pose.
4. If no same-version reference exists, document the version gap and keep the export gate closed rather than silently substituting a PES2021 rig.

## Sources
- `https://github.com/zocram4cc/GodotFootball/blob/6562646f61864192906776b6e28750e8717ea828/docs/re/pes-re-face-rig.md`
- `https://github.com/zocram4cc/GodotFootball/blob/6562646f61864192906776b6e28750e8717ea828/docs/re/pes-re-face.md`
- `https://github.com/the4chancup/unlimited-tool-works/blob/4535fea07b7ce45a273175db9ed325b532a29188/crates/libs/model_convert/src/skeletons/render_parents.rs`
