# KeeyX Phase 168 — Body v11 Package Pairing Inventory

## Scope

Read-only inspection of the uploaded `New.Body.Global.Model.v11.zip`, specifically the `common_package.fpk.xml` manifest and its entry paths. This phase does not claim a completed per-vertex FMDL-to-SKL influence mapping.

## Manifest facts

The archive contains 127 FMDL files and seven SKL files. The package manifest lists these skeleton assets:

- `Assets/pes16/model/character/common/body.skl`
- `Assets/pes16/model/character/common/boots.skl`
- `Assets/pes16/model/character/common/face.skl`
- `Assets/pes16/model/character/common/hand_l.skl`
- `Assets/pes16/model/character/common/hand_r.skl`
- `Assets/pes16/model/character/referee_flag/scenes/referee_f_close.skl`
- `Assets/pes16/model/character/referee_flag/scenes/referee_flag.skl`

The same manifest lists the following relevant model entries in the common character folder:

- `arm.fmdl`, `arm_cap.fmdl`, `arm_glove.fmdl`, `arm_glove_cap.fmdl`, `arm_half.fmdl`
- `facial.fmdl`, `eye.fmdl`, `eye_new.fmdl`, `mouth.fmdl`
- `hand_l.fmdl`, `hand_r.fmdl`
- Additional clothing, accessory, referee, and presentation models.

The referee SKL/FMDL files are listed under the separate `referee_flag/scenes` path. This path distinction is useful evidence for scoping those assets.

## Pairing conclusion

The FPK XML is an entry manifest, not an explicit binding table: it lists SKL and FMDL paths but does not declare a per-FMDL skeleton reference. Therefore, filename/role pairings such as `facial.fmdl` with `face.skl`, `hand_l.fmdl` with `hand_l.skl`, or `arm.fmdl` with `body.skl` remain candidate pairings until verified from FMDL embedded bone names, active mesh bone groups, and matching SKL records.

Do not infer that every model in the common folder uses `body.skl`, or that every similarly named FMDL uses the similarly named SKL, solely from the manifest.

## Next validation gate

For each candidate pair, produce a report containing:

1. FMDL embedded bone names and indices.
2. Each mesh's bone-group index list resolved to embedded bone names.
3. Every active vertex influence resolved through the local bone-group slot to a bone name.
4. SKL name lookup results for every used bone, including missing and duplicate matches.
5. Explicit candidate-pair evidence and unresolved ambiguity.

Only after the name mapping is complete should transform convention, hierarchy, inverse-bind generation, and deformation parity be tested.

## Safety and integration status

- No GLB was generated.
- No unverified skeleton or inverse-bind matrices were copied from the reference GLB.
- No model was integrated into Master League.
- No APK or `.Xsave` file was modified.
