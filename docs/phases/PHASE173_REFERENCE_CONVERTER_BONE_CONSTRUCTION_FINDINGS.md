# KeeyX Phase 173 — Reference Converter Bone Construction Findings

## Sources inspected

Independent reference project: `the4chancup/pes-fmdl-blender`.

Files inspected:
- `pes-fmdl/FmdlFile.py` — FMDL bone record parsing.
- `pes-fmdl/PesSkeletonData.py` — named skeleton reference data, including separate SKL and render-parent relationships.
- `pes-fmdl/IO.py` — Blender armature bone construction and FMDL bone export.

## Confirmed reference behavior

### 1. FMDL four-float fields are not treated as universal transforms

The parser stores the two groups as `localPosition` and `globalPosition`, but the source explicitly warns that these names are misleading and that their semantics vary across games and even between bones in one model.

### 2. Known PES bones use a curated reference skeleton

In `IO.py:addBone`, when a bone name exists in `PesSkeletonData.bones`, the converter uses that reference entry's `startPosition`, `endPosition`, and `renderParent` to construct the Blender edit bone.

The reference coordinates are converted as:
`(x, y, z) -> (x, -z, y)`

This is an axis remapping used by that Blender importer. It is evidence for that converter's coordinate convention, not yet proof that KeeyX's target runtime or glTF exporter should apply the same conversion without validation.

### 3. Render hierarchy is deliberately separate from SKL hierarchy

The reference skeleton records both `sklParent` and `renderParent`. The Blender importer uses `renderParent` to attach known bones in the displayed armature. Its export path uses `sklParent` when writing FMDL bone parent relationships.

This directly confirms that the SKL parent hierarchy and the render/Blender hierarchy are distinct concepts in the reference implementation. The SKL parent column must not be blindly reused as the visual bone hierarchy.

### 4. Unknown bones use the FMDL fallback fields

For a bone name absent from the curated reference skeleton, `IO.py:addBone` falls back to:
- head = FMDL `localPosition` XYZ after the same axis remapping;
- tail = FMDL `globalPosition` XYZ after the same axis remapping;
- parent = the FMDL embedded parent.

This is consistent with the parser warning: those fields are used as bone endpoint positions by this importer, not as a universal quaternion-plus-translation transform pair.

### 5. Export path uses reference SKL parent and start position

The reference `exportBones` path obtains known bones' `sklParent` and `startPosition` from `PesSkeletonData`, orders parents before children, and creates FMDL bone records with the selected location. It writes the location into the FMDL global-position vector with W=1 and a zero local-position vector.

This behavior is an exporter-specific reconstruction, not a general glTF inverse-bind algorithm.

## Consequences for KeeyX

- Do not interpret FMDL's two four-float fields as a quaternion and translation matrix.
- Do not use FMDL parent IDs as a substitute for the curated render hierarchy when constructing a reference-style armature.
- Do not use SKL parent IDs as the render hierarchy.
- The reference's `(x, -z, y)` axis mapping is a strong candidate to test, but it must be verified against known geometry and the reference GLB before adoption.
- The reference converter's armature display logic does not itself prove correct glTF skin matrices or inverse-bind matrices.

## Next validation gate

Use a minimal, known body/face sample to compare:
1. SKL start positions by bone name against the reference skeleton position table.
2. FMDL fallback endpoints after axis remapping for bones absent from the reference table.
3. Rest-pose bone endpoints and parent attachments in the reference GLB.
4. A controlled nontrivial joint rotation and resulting skinned vertex positions.

Only after this comparison should KeeyX implement a glTF node hierarchy and inverse-bind construction. Keep ambiguous model-to-SKL assignments quarantined.

## Integration status

No GLB was generated. No model was assigned to Master League. No APK or `.Xsave` was modified.
