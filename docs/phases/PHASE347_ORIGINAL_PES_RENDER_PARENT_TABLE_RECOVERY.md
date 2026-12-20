# PHASE347 — Original PES Render-Parent Table Recovered for PES21 ARM Helpers

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` at `3c98cf524db288ba68a6f2d26670cda5bbea3ab5`  
Archive: `New.Body.Global.Model.v11.zip`

## Objective

Find a direct render-parent declaration for the four active ARM skin-helper bones that were absent from the modern Rust render-parent table.

## 1. Source recovered

Repository: `the4chancup/pes-fmdl-blender`  
File: `pes-fmdl/PesSkeletonData.py`

The source defines:

```python
class Bone:
    def __init__(self, name, sklParent, renderParent, startPosition, endPosition):
        self.name = name
        self.sklParent = sklParent
        self.renderParent = renderParent
        self.startPosition = startPosition
        self.endPosition = endPosition
```

The file's comment describes the following table as the actual bone vectors rendered in the editor. This is a direct `renderParent` field, not the fold/weight-transfer table.

## 2. Four exact skin-helper declarations

| Bone | Explicit `renderParent` |
|---|---|
| `dsk_upperarm_skin_t_l` | `sk_upperarm_l` |
| `dsk_upperarm_skin_l` | `dsk_upperarm_skin_t_l` |
| `dsk_upperarm_skin_t_r` | `sk_upperarm_r` |
| `dsk_upperarm_skin_r` | `dsk_upperarm_skin_t_r` |

The same source's `skeletonBones['PES2019']['body']` list explicitly adds all four names. All four also exist in the exact 175-bone PES21 `body.skl` in the Body v11 archive.

The source positions for `dsk_upperarm_skin_l/r` match the values previously found in the Body v11 skeleton data. The `skin_t` entries use the upperarm position as their start point and the skin bone as their end point, consistent with the declared chain.

## 3. Cross-check against the modern Rust table

The modern `the4chancup/unlimited-tool-works` `render_parents.rs` table and the Python `PesSkeletonData.py` table were parsed and compared after intersecting with the exact Body v11 `body.skl` name set:

| Measure | Count |
|---|---:|
| Python render-parent body entries | 84 |
| Rust render-parent body entries | 67 |
| Shared body entries | 65 |
| Conflicting parents among shared entries | **0** |
| Union of body names with explicit metadata | 86 |
| Explicit parent edges in union | 85 |
| Explicit root entries in union | 1 (`dsk_hip`) |

Python-only body rows include the four skin helpers, hip/thigh/leg helper chains, belly helper bones, and pants helper bones. The two Rust-only body entries are `dsk_ear_b_l/r`. The 65 shared parent declarations agree exactly.

This demonstrates that the modern Rust table is not a complete transcription of all body render-parent rows in the original Python metadata. It also shows no parent conflicts across the shared body rows.

## 4. Interpretation and scope

The explicit Python render-parent metadata resolves the **candidate editor/render hierarchy** for the four skin-helper bones. It is materially stronger than inferring parentage from bind transforms or using fold targets.

However:

- The Python source is legacy community metadata associated with PES2018/PES2019.
- The exact Body v11 `body.skl` is PES21 by byte identity.
- The four bones are present in both the legacy table and the exact PES21 skeleton.
- The metadata has not been confirmed against a PES21 game-runtime trace for this exact Body v11 package.

Accordingly, the table is suitable for a better diagnostic candidate and subsequent visual/pose inspection, but not by itself a release approval.

## 5. Effect on earlier phases

- PHASE345 remains correct that FMDL subset parent indices and fold targets do not establish render parentage.
- PHASE345's implication that no explicit render-parent metadata existed for the four helpers is superseded by this source.
- PHASE346's archive-wide FMDL parent survey remains valid.
- PHASE344's 67-edge candidate remains a historical diagnostic; PHASE348 combines the compatible body entries from both render-parent sources.

## Project impact

- Original ZIP, FMDL, SKL, FTEX and other source members unchanged.
- No production GLB or Android runtime asset changed.
- No player assignment, Master League data, or `.Xsave` changed.
- This phase records a stronger explicit render-parent source and authorizes only diagnostic regeneration.

## References

- Original `PesSkeletonData.py`: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/PesSkeletonData.py
- Modern render-parent table: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/render_parents.rs
- Separate fold/weight-transfer table: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/fold.rs
- Exact PES21 body SKL identity: PHASE340.
