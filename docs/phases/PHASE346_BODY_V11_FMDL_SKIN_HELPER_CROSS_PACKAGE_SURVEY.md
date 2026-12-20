# PHASE346 — Body v11 Cross-Package FMDL Skin-Helper Survey

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: `main` after PHASE345  
Archive: `New.Body.Global.Model.v11.zip`

## Objective

Determine whether other FMDL members in the same Body v11 archive provide stronger parentage evidence for the four ARM skin-helper bones, and record their transform relationships against the exact PES21 body skeleton.

## 1. Archive-wide FMDL parser coverage

The existing read-only FMDL parser was run against all 127 FMDL members in the archive:

- 125 parsed successfully.
- 2 did not parse with this ARM-focused parser:
  - `shadow.fmdl`: parser requires a tangent attribute not present in this file.
  - `d2_target.fmdl`: does not contain the expected character-model block set.
- These are parser coverage limitations, not evidence that either source file is corrupt.

## 2. Skin-helper occurrence and FMDL parent results

| Bone | Parsed FMDL occurrences | FMDL parent values observed |
|---|---:|---|
| `dsk_upperarm_skin_l` | 38 | `-1` in all occurrences |
| `dsk_upperarm_skin_r` | 29 | `-1` in all occurrences |
| `dsk_upperarm_skin_t_l` | 30 | `-1` in all occurrences |
| `dsk_upperarm_skin_t_r` | 21 | `-1` in all occurrences |

The bones appear across common arm/inner variants and uniform/sleeve models. The repeated `-1` values confirm that these FMDL subsets do not encode parent links for the four names. They do not prove that the full PES21 render hierarchy also uses roots, because these parent indices are scoped to each FMDL's own bone subset.

This strengthens PHASE345's conclusion that the FMDL parent field cannot independently fill the missing render-parent edges.

## 3. PES21 bind-matrix relative-transform observations

The four names have exact bind matrices in the 175-bone PES21 body skeleton. Relative transforms were calculated as:

`M_local(candidateParent) = inverse(M_world(candidateParent)) × M_world(child)`

The following values are useful geometric observations, not a hierarchy proof:

- `dsk_upperarm_skin_t_l` is almost coincident with `sk_upperarm_l` in bind space (relative translation approximately zero; relative rotation differs from identity by less than (10^{-7}) in max component).
- `dsk_upperarm_skin_t_r` is almost coincident with `sk_upperarm_r` (relative translation approximately zero; relative rotation differs from identity by about (5.1×10^{-7})).
- `dsk_upperarm_skin_l` is approximately 0.157144 source units from `dsk_upperarm_l`; their relative rotation is within about (6.3×10^{-7}) of identity.
- `dsk_upperarm_skin_r` is approximately 0.157144 source units from `sk_upperarm_r`; their relative rotation is within about (5.2×10^{-7}) of identity.
- Left/right relationships are not perfectly symmetric when compared against every possible candidate parent; small differences remain in the source matrices.

These observations suggest that the helper bones encode upperarm-aligned positions. They do not identify which node the runtime uses as their render parent. A child transform can be expressed relative to several candidate parents; numerical factorization alone does not establish the semantic parent relationship.

## 4. Why fold targets remain excluded from hierarchy inference

PHASE345 established that `fold.rs` is used to transfer vertex weights when a target PES version lacks a source bone. The four fold targets are not render-parent declarations. PHASE346 does not reinterpret them.

## 5. Updated evidence status

| Evidence source | What it establishes | What it does not establish |
|---|---|---|
| FMDL parent index across 125 parsed files | All observed helper entries are subset roots | Full runtime render parents |
| PES21 SKL matrices | Exact helper bind transforms and candidate relative transforms | Semantic parent selection |
| `render_parents.rs` | The community converter treats absent entries as render roots | Exact engine hierarchy for this package |
| `fold.rs` | Weight recipient when target skeleton lacks the helper | Render parent |
| Mesh weights | All four helpers are genuinely used by the ARM geometry | Parentage |

**Decision:** keep the PHASE344 render-parent diagnostic candidate unchanged. Do not substitute the fold table or the plausible geometric parent hypotheses into the GLB hierarchy.

## 6. Next evidence needed

1. An exact PES21 model/runtime export retaining render-parent edges for these helper bones.
2. Or an independently measured animation pose that differentiates the candidate parent relationships.
3. A known-pose deformation comparison of the ARM mesh using the exact source weights and bind matrices.
4. A second independent check of matrix convention and glTF coordinate basis.

## Project impact

- Original ZIP and all source member bytes unchanged.
- No GLB regenerated, replaced, or promoted.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- The PHASE344 diagnostic remains diagnostic-only.
- No unverified parent mapping introduced.

## References

- PHASE340: exact PES21 body SKL identity.
- PHASE343: PES21 template bind source.
- PHASE344: render-parent diagnostic GLB.
- PHASE345: skin-helper parentage vs weight-fold audit.
- Render-parent table: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/render_parents.rs
- Fold table: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/fold.rs
- Retarget implementation: https://github.com/the4chancup/unlimited-tool-works/blob/main/crates/libs/model_convert/src/skeletons/retarget/mod.rs


## PHASE347/348 correction — broader render-parent source

The archive-wide FMDL survey remains valid: repeated FMDL subset parent indices for the skin helpers are all `-1`, which does not define the complete render hierarchy. A separate explicit `renderParent` declaration has since been found in the original PES-FMDL-Blender `PesSkeletonData.py`. The fold table remains weight-transfer-only and must not be used as a parent table. PHASE348 records the merged-table diagnostic candidate and its limits.
