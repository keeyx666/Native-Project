# Phase 198 — Material Channel Semantics: Evidence Gate

## What the current evidence establishes
- Phase 194 established exact basename matches for eight texture stems and 85 individual material-slot references.
- Phase 196 validated the complete expanded mip payloads for all 17 FTEX files.
- Phase 197 decoded the top mip to pixels for the nine BC1 files and the single BC7 file.
- The visual probe shows that several suffix families are not ordinary display-color images.

## What is not established
The current reports do not establish the meaning or channel order of `bsm`, `nrm`, `srm`, or `trm` for every shader. A suffix is useful as a search hint, but it is not enough to decide:
- whether a texture is sRGB or linear;
- whether RGB channels are packed as specular/roughness/metallic or another layout;
- whether alpha is opacity, gloss, mask, or unused;
- whether a normal map uses a particular tangent-space convention or channel orientation;
- which Filament material parameters should receive each channel.

No automatic suffix-to-Filament-parameter mapping has been enabled.

## Required evidence before material binding
For each candidate material instance, the next audit must capture:
1. FMDL shader and technique identifiers;
2. exact texture slot labels and referenced texture path;
3. the corresponding shader parameter/semantic definition from a matching PES shader reference or verified in-game material;
4. decoded channel statistics and alpha distribution;
5. a controlled render comparison using a known UV-mapped mesh.

Only rows with all required evidence can be promoted from candidate to verified binding. Unknown or externally supplied textures remain unresolved.

## Integration boundary
No channel was assigned to a Filament parameter, no GLB material was altered, and no source texture was copied into the app. No player model was assembled or assigned to Master League. No APK or `.Xsave` was modified.
