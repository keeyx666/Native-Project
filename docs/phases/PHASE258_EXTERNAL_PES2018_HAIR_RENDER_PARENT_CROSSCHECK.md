# PHASE258 — External PES2018 Render-Parent Map Cross-Check for Hair Bones

## Scope
A read-only name match was performed between the 11 bones used by the five compact KeeyX hair-high models and two public PES tooling references:
- `the4chancup/pes-fmdl-blender` `PesSkeletonData.py`
- `the4chancup/unlimited-tool-works` `crates/libs/model_convert/src/skeletons/render_parents.rs`

These are external PES2018-era references, not the exact PES18 Xbox 360 runtime skeleton asset. The second file explicitly provides render-parent relationships; these are for constructing a display hierarchy and must not be silently treated as authoritative animation/SKL parent indices.

## Exact 11-name cross-match
All 11 KeeyX hair-high bone names are present in the external render-parent map:

| KeeyX bone | External render parent |
|---|---|
| sk_neck | sk_chest |
| sk_head | sk_neck |
| dsk_neckback | sk_neck |
| dsk_scm | sk_neck |
| skf_jaw | sk_head |
| skf_brow_o_l | skf_glabella |
| skf_brow_i_l | skf_glabella |
| skf_brow_i_r | skf_glabella |
| skf_brow_o_r | skf_glabella |
| skf_cheek_s_l | skf_jaw |
| skf_cheek_s_r | skf_jaw |

## Interpretation
The name match is exact and covers all 11 model bones. It provides a useful candidate render tree and independently supports the expected semantic grouping: neck/head base, jaw, brows, and cheeks.

However, two required parent names are absent from the 11-bone subset:
- `sk_chest`
- `skf_glabella`

The external render map also does not establish whether the KeeyX X360 hair-high subset should contain these omitted bones as explicit skeleton nodes, whether the game supplies them from a wider character skeleton, or whether the exporter should attach those children to a reduced synthetic root.

The PES2018 `PesSkeletonData.py` further distinguishes `sklParent` from `renderParent`. In its bone construction data, the four base/neck bones have explicit `sklParent` values (sk_neck → sk_chest, sk_head → sk_neck; dsk_scm and dsk_neckback have no sklParent entry there), while facial helper entries are represented with render-parent hints. This is another reason not to promote the render map to authoritative SKL parent indices.

## Gate status
- Exact 11/11 bone-name match in external PES render-parent map: CONFIRMED.
- Candidate render-parent relations for all 11: CONFIRMED as external display metadata.
- Exact PES18 X360 animation/SKL parent-index table: NOT ESTABLISHED.
- Parent nodes sk_chest and skf_glabella included in this compact model: NO.
- Matrix role and coordinate convention: still require separate validation.
- Skinned GLB/runtime integration: NOT APPROVED.

## Next validation
1. Determine whether the production PES18 skeleton supplies the omitted parent nodes externally.
2. Compare the 11 reference matrices with a matching PES18+ SKL or known-good engine skeleton record.
3. Build a diagnostic-only render hierarchy that preserves missing parents as explicit external nodes only if validated; otherwise keep a geometry-only preview.
4. Do not change model data, append guessed parents to the runtime skeleton, or export final skin inverse-bind matrices from render-parent metadata alone.

## Sources
- `https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/PesSkeletonData.py`
- `https://github.com/the4chancup/unlimited-tool-works/blob/4535fea07b7ce45a273175db9ed325b532a29188/crates/libs/model_convert/src/skeletons/render_parents.rs`
- `https://github.com/the4chancup/pes-model-blender/blob/master/format.txt`
