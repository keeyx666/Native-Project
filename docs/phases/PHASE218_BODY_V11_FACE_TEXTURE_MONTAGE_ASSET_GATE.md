# PHASE218 — BODY V11 FACE TEXTURE AND MONTAGE ASSET AVAILABILITY GATE

Date: 2026-12-19  
Branch: main  
Scope: read-only inventory of the extracted Body Global Model v11 archive for face-related FTEX and montage inputs. No image decoding, GLB export, or source modification was performed.

## Inventory result

The extracted archive contains 17 `.ftex` files in total:
- 16 common character textures under `common/sourceimages/#windx11/`, covering thigh, accessory, and grlong roles.
- 1 unrelated `d2_target` UI texture under `model/game2d/`.

The extracted tree contains no face-skin or eye texture set and no montage data directory. In particular, the following face-path inputs are absent from this archive:
- face skin/base texture (e.g. montage FaceSKIN or a real-face face texture);
- face normal/specular/translucent texture set;
- eye/sclera/occlusion textures;
- montage skin shape streams;
- montage face-part streams and `parts.bin`;
- skull lattice data and FaceData presets/player data;
- `facebonepoint.bin` anchors;
- per-player real-face `face_diff.bin` calibration and `face_high.fmdl` pack.

The supplied `facial.fmdl` and `face.skl` are present, but they are only the generic face mesh and shared face skeleton inputs. They do not supply the missing montage geometry/texture/calibration resources.

## Why this blocks a visual neutral preview

A geometry-only preview could display untextured polygons, but it would not satisfy the agreed sample acceptance criteria of a visually inspected face with validated material bindings. Assigning body or thigh textures to the face would be an unsupported substitution and is not permitted.

A static collapse-to-head preview remains a possible diagnostic-only geometry test, but it must be clearly labeled untextured and must not be registered as a player model. It is not a substitute for the requested face sample.

## Decision

**PASS:** archive inventory completed; the supplied face mesh and skeleton files are present.

**BLOCKED:** complete face material validation and a visually meaningful neutral face preview because the required face texture and montage/real-face resources are not included in this Body v11 archive.

No arbitrary texture was assigned. No GLB was generated. No player registry, Android UI, APK, or `.Xsave` data was changed.

## Required source package for the next visual gate

Provide the matching PES face asset package for the intended path:
- For a generic/edit face: the matching montage assets and face texture set (including FaceSKIN, skin/parts streams, skull data, parts map, facebonepoint anchors, and associated eye textures).
- For a scanned player face: that player's matching `face.fpk` contents, including `face_high.fmdl`, `face_diff.bin`, hair/oral assets as applicable, and its sourceimages texture set.

The generic/edit-face and scanned real-face paths must not be mixed. The chosen path and player identity must be grounded in the actual supplied package before integration.
