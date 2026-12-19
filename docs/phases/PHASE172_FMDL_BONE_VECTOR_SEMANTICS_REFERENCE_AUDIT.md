# KeeyX Phase 172 — FMDL Bone Vector Semantics: Reference Audit

## Purpose

Determine whether the two four-float values stored in each FMDL bone record can safely be interpreted as local and global transforms for glTF skeleton construction.

## Independent parser finding

The independent `the4chancup/pes-fmdl-blender` parser reads each FMDL bone record using:

`<HhHHQ4f4f`

and exposes the two four-float groups as `localPosition` and `globalPosition`. Crucially, the parser's own `Bone` model explicitly warns that these field names are misleading: their exact semantics appear to vary across games using FMDL, and can vary between bones within the same model.

Reference:
- `https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/FmdlFile.py`
- The warning is in the `FmdlFile.Bone` class immediately above the `localPosition` and `globalPosition` members.
- The record unpacking is in `FmdlFile.parseBones`.

## Consequence for Body v11

The two four-float groups must not be assumed to be:
- a translation vector;
- a quaternion rotation;
- a local transform and a global transform;
- interchangeable with the SKL 3x4 model-space bind transform.

Although the parser names the fields, it expressly cautions that the names do not establish universal semantics. This explains why a direct numeric comparison of one FMDL vector group to SKL translation slots can show large differences without proving a coordinate-basis error or a bad SKL pairing.

The earlier Phase 171 comparison is retained as a raw numeric diagnostic only. Its field interpretation is not promoted to a transform-convention conclusion.

## Current validated facts

- FMDL bone records contain two 4-float groups after the name/parent/bounding-box metadata.
- FMDL embedded parent references form a separate hierarchy from the SKL record parent field.
- The independent parser builds FMDL parent/child links from the signed parent ID and checks for parent loops.
- The independent parser explicitly warns that the two vector groups' semantics are context-dependent.

## Required next step

Before composing any matrices, inspect the independent converter's actual model-to-Blender handling for FMDL bones and the corresponding SKL integration. Trace how the converter uses the two FMDL fields, whether it substitutes SKL transforms, and how it constructs Blender bone rest matrices. Then reproduce that behavior on a small, known model and compare the resulting world-space bone origins/orientations against the supplied reference GLB by bone name.

Do not infer matrix semantics from field labels or a single matching translation.

## Integration status

No transform convention is approved. No GLB was generated, no model was assigned to Master League, and no APK or `.Xsave` data was modified.
