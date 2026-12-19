# Phase 192 — Body v11 Package Manifest and Material Binding Gate

## Package manifest inspection
The supplied `common_package.fpk.xml` was read directly from `New.Body.Global.Model.v11.zip`. It lists the shared character package members, including:
- `body.skl`, `boots.skl`, `face.skl`, `hand_l.skl`, and `hand_r.skl`;
- referee skeletons `referee_f_close.skl` and `referee_flag.skl`;
- common character FMDL components such as `arm.fmdl`, `facial.fmdl`, `hand_l.fmdl`, `hand_r.fmdl`, `neck.fmdl`, `mouth.fmdl`, clothing components, and accessory FMDLs.

The manifest is a package-membership list. Its `References` element is empty and it does not specify an explicit per-FMDL skeleton assignment or per-material FTEX binding.

## Parser update
The existing read-only `tools/pes_model/fmdl_skin_material_preflight.py` now emits the resolved material-instance table for each FMDL, including shader/technique names and texture slot/file/directory references. This exposes the data needed for a package-level cross-reference report without guessing from filenames.

## Current result
- Package membership is confirmed from the supplied XML.
- The FMDL parser now exposes texture references attached to material instances.
- The manifest alone does not prove which external FTEX belongs to which FMDL material slot.
- The complete package-wide material-to-FTEX cross-reference has not yet been generated or independently checked.

## Integration boundary
No texture was assigned to a GLB or app asset. No player model was assembled or assigned to Master League. No APK or `.Xsave` was modified.

## Next gate
Run the updated FMDL parser over all 127 package FMDLs, normalize each material texture directory/filename, resolve it against the 17 supplied FTEX paths, and report missing, ambiguous, and unused references. Only then select a representative material for visual validation.
