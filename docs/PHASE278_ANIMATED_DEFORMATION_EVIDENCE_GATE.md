# PHASE278 — Animated Deformation Evidence Gate

## Current verified scope
The PES2018 CPK release-inventory workflow downloads `dt32_x36.cpk` through `dt35_x36.cpk` by default and extracts a bounded candidate set from `dt32_x36.cpk`. The current WESYS decoder allowlist is `.model`, `.mtl`, `.skl`, `.bin`, and `.dds`. The current extracted/decoded audit has established static MODEL v19 geometry, the body skeleton hierarchy, arm palette names, candidate affine matrices, and arm bind-pose numerical consistency.

## Why animated deformation is still blocked
The current #44 candidate set and workflow report do not provide a decoded, identified animation clip with:
- a verified animation container/header and track table,
- keyframe time/value streams,
- target bone identifiers or indices,
- interpolation semantics,
- a known relation to the 76-record body skeleton.

The repository's existing `glb_animation_skinning_validator.py` validates animation channels in an already-produced glTF/GLB. It is not a PES2018 animation-container decoder and cannot establish the source engine's joint/group lookup semantics.

## Required next evidence
1. Inventory all candidate file extensions and WESYS payload signatures across the relevant release CPKs, including `dt36_x36.cpk` where needed.
2. Identify animation-like files from repeatable structure evidence (headers, record counts, track names, and references), not extension guesses alone.
3. Decode one short known clip and map every track to a named body.skl record.
4. Establish keyframe interpolation and transform application convention.
5. Apply the clip to the skeleton, skin the arm with the proven inverse matrices, and compare a diagnostic posed preview against a trusted reference.
6. Only then decide the runtime interpretation of the arm model's bone-group table and approve renderer integration.

## Safety of conclusions
No animation playback, non-bind-pose deformation, or runtime joint/group lookup is claimed as validated. The bind-pose result in PHASE277 remains valid only for the static source pose and tested matrix pairings. No Android renderer code is changed by this phase.
