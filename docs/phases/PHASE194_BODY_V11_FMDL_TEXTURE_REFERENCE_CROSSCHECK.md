# Phase 194 — Body v11 FMDL Material Reference Cross-Check

## Method
The supplied archive was extracted and all 127 FMDL files were parsed with the read-only FMDL preflight. The parser was extended locally to expose each material instance's shader/technique and texture assignment slots. Texture matching was deliberately conservative: compare the referenced texture basename stem with the supplied FTEX basename stem, ignoring only the differing file extension. No semantic substitutions were made.

## FMDL parser results
- FMDL discovered: 127
- FMDL parsed: 127
- File parse errors: 0
- Mesh errors: 0
- Material instances: 156
- Material texture-slot references: 504
- Unique referenced texture stems: 76

## Cross-check against the 17 supplied FTEX files
- Unique referenced stems with exactly one supplied FTEX basename match: 8
- Unique referenced stems with no supplied FTEX basename match: 68
- Ambiguous basename matches: 0
- Individual material-slot references whose stem matches one of the supplied FTEX files: 85

The eight matching stems are:
- `accessory_bsm`
- `accessory_nrm`
- `accessory_srm`
- `accessory_trm`
- `d2_target_alp_nomip`
- `thigh_nrm`
- `thigh_srm`
- `thigh_trm`

Nine supplied FTEX stems are not referenced by an exact basename stem in the parsed FMDLs:
- `grlong_bsm`, `grlong_nrm`, `grlong_srm`
- `thigh_1_bsm`, `thigh_2_bsm`, `thigh_3_bsm`, `thigh_4_bsm`, `thigh_5_bsm`, `thigh_6_bsm`

## Interpretation and limitations
This proves only exact basename correspondence between material texture references and files physically present in this archive. The 68 unmatched referenced stems are not necessarily broken assets: they may be supplied by the base game, another package, or an external texture collection. Conversely, the nine unreferenced FTEX files may be intended for a different package or variant. The package manifest does not establish a mapping for these cases.

The eight matches are candidates for controlled texture inspection, not yet proof of correct UVs, channel interpretation, color space, normal-map convention, or final runtime material appearance.

## Integration boundary
No textures were assigned to GLB materials or copied into the app. No player model was assembled or assigned to Master League. No APK or `.Xsave` was modified.
