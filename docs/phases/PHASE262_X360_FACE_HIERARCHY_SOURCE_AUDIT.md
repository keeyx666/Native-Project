# PHASE262 — X360 Face Hierarchy Source Audit and GLB Gate

## Objective
Determine whether the currently recovered PES2018 Xbox 360 face-high MODEL data contains an authoritative bone-parent hierarchy, and identify the exact missing source required to finish the rig.

## Evidence inspected
1. Five decoded X360 face/hair model samples used by PHASE261.
2. Existing X360 MODEL section inventory and section-0 bone-group interpretation documented in PHASE223–228.
3. The pinned PES2018 `PesSkeletonData.py` reference data.
4. The external PES2021 face-rig reverse-engineering report:
   `https://github.com/zocram4cc/GodotFootball/blob/6562646f61864192906776b6e28750e8717ea828/docs/re/face-rig.md`
   (the source file actually inspected is `docs/re/pes-re-face-rig.md` at the same pinned revision).

## Findings

### 1. X360 section-0 bone groups are not a hierarchy
The decoded X360 section-0 records already mapped in PHASE227 are arrays of global bone IDs used as per-mesh influence palettes. Vertex bone-index bytes address these local palettes. They explain skinning index resolution but do not encode a parent index for each bone. Treating these arrays as a hierarchy would create an invalid skeleton.

### 2. No authoritative parent-index table recovered from the current model sample set
The inspected X360 MODEL records provide bone names, 3×4 matrices and mesh influence palettes. The current validated parser output does not establish a parent-index field or an unambiguous parent table. No parent relation has been inferred from bone ordering, influence palettes, or matrix similarity.

### 3. PES2018 generic skeleton metadata is useful, but not sufficient
The pinned PES2018 skeleton metadata distinguishes skeleton-parent and render-parent relationships. It can provide a diagnostic reference graph, but it is not proven to be the original X360 face-high runtime hierarchy. In particular, helper-bone parent relationships differ between skeleton and render contexts; collapsing these into one parent map is unsafe.

### 4. PES2021 face-rig research is version-mismatched evidence
The inspected PES2021 report describes a 49-bone `face.skl` bind skeleton plus separate 31-bone animation and render `.ask` rigs. It documents a head-anchored facial rig and version-specific calibration behavior. This is valuable evidence about PES family conventions, but it does not prove that PES2018 Xbox 360 uses the same files, hierarchy, matrix semantics, or runtime composition. It must remain a comparative reference, not a source of X360 parent indices.

### 5. Source availability check
The currently mounted audit workspace contains the extracted per-player `face_high_x360.model` and texture assets, but no directly inspectable `face.skl`, `body.skl`, `face_render_skel.ask`, or `face_anim_skel.ask` source file. GitHub code searches for PES2018 `face.skl` did not identify a version-matched public hierarchy source. The PES2021 documentation is available, but remains version-mismatched.

## Safe diagnostic hierarchy policy
A diagnostic graph may be generated only with explicit provenance labels:
- **Confirmed X360 data:** bone names, decoded 3×4 matrices, influence palettes and vertex influences.
- **PES2018 reference hypothesis:** parent edges copied from the pinned generic skeleton/render-parent metadata, each edge tagged with its source context.
- **Unknown:** every X360 parent edge not directly supported by version-matched data.

Unknown parent edges must remain roots/placeholders; do not silently attach all facial bones to `sk_head` or derive parents from matrix translations. Any preview built from the hypothesis graph must be labeled diagnostic and must not be exported as a production skinned GLB.

## Required source to unblock the hierarchy
Recover a version-matched PES2018 Xbox 360 skeleton source from the relevant game archive/release, ideally:
1. the face/body skeleton definition containing bone names, parent indices and bind transforms; or
2. the actual X360 runtime/asset metadata that maps MODEL bone IDs to parent IDs.

If such a file exists in one of the large release archives, it must be extracted and inspected before implementation. The per-player face MODEL alone has not yielded that mapping.

## Gate status
- X360 bone-name and matrix inventory: PASS for the five decoded samples.
- Vertex-to-local-palette-to-global-bone resolution: PASS (PHASE227).
- X360 parent-index hierarchy: BLOCKED — not present in the currently validated interpretation.
- PES2018 reference graph: available for diagnostics only.
- PES2021 face rig: comparative research only; not version-compatible proof.
- Production decoder/runtime changes: NOT APPROVED.
- Final skinned GLB export: BLOCKED pending authoritative hierarchy and transform-order validation.

## Next action
Continue with a diagnostic transform evaluator that keeps confirmed matrix data separate from hypothesis parent edges. Do not alter the production decoder or claim final GLB readiness until a version-matched parent source is recovered.
