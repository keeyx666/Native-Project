# PHASE378 — PES18 Playersuit Skinned GLB Diagnostic and Rig Gate

Date: 2026-12-24 (Asia/Jakarta)  
Repository: \`keeyx666/Native-Project\`  
Working branch: \`KeeyX-PES-New\`  
Verified commit: \`02d8f69dfb57d3d234ffbceea88ed1bb39a4ab7a\`  
Production \`main\` was not modified.

## 1. Result

A diagnostic skinned GLB was exported from a hash-verified PES18 X360 source pair. The source mesh is \`playersuit.model\` from \`dt32_x36.cpk\`, using the exact \`body.skl\` skeleton hierarchy from the same CPK.

This is a real, structurally validated MODEL v19 mesh with skin weights and a 51-joint palette. It is **not yet a production player asset**. The GLB intentionally uses a neutral material and is only a rest-pose/skin-mapping diagnostic. No player identity is assigned.

## 2. Source provenance and hashes

Pinned source:
- CPK: \`dt32_x36.cpk\`
- Size: 267,567,962 bytes
- SHA-256: \`4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b\`

Exact CPK entries:
- MODEL: \`common/character1/model/character/parts/playersuit/playersuit.model\`
- SKL: \`common/character1/model/character/body/body.skl\`

Both entry ranges are read from the validated CPK TOC with bounds checks. The source CPK itself is SHA-256 checked before census/export. The runner removes source CPKs after the metadata and diagnostic artifacts have been uploaded.

## 3. Mesh and skinning validation

Validated mesh:
- MODEL version: 19
- Geometry count: 1
- Mesh count: 1
- Vertices: 6,766
- Triangles: 10,848
- MODEL bone-name/matrix palette: 51
- Active weighted vertex slots: 18,076
- SKL full skeleton: 76 bones
- SKL hierarchy roots: 47
- Palette root joints in diagnostic GLB: 33
- Weight-sum minimum: 0.9999182820320129
- Weight-sum maximum: 1.0000001192092896

Every MODEL palette name is present in \`body.skl\`; the ancestor chain for each palette bone also resolves in the SKL hierarchy. The diagnostic exporter retains the MODEL-specific per-bone matrices rather than overwriting helper-bone values with a shared SKL value.

## 4. Transform and rest-pose checks

The MODEL Section-0 3x4 bone payloads were compared with the numeric inverse of same-name SKL 3x4 payloads. Of 51 compared bones:
- 34 match within 1e-5.
- 49 match within 1e-4.
- 49 match within 1e-3.
- The largest mismatch is approximately 0.406460406 and belongs to helper bones \`dsk_deltoid_l\` and \`dsk_deltoid_r\`.

All 17 compared core-rig bones available in this palette match within 1e-4. The helper outliers are deliberately preserved as MODEL-specific data, not normalized away.

The exporter derives local node transforms from the SKL parent graph, then verifies:
- Maximum parent-composed global-bind matrix error: \`3.3306690738754696e-16\`
- Maximum CPU rest-pose vertex displacement: \`4.440892098500626e-16\`

These are algebraic consistency checks in the source coordinate basis. They do **not** independently prove the PES runtime's render hierarchy, matrix convention, inverse-bind interpretation, animation semantics, or physical renderer behavior.

## 5. GLB artifact validation

Diagnostic GLB:
- Filename: \`playersuit-rest-pose-diagnostic.glb\`
- Size: 464,504 bytes
- SHA-256: \`ad25ea259e17a3fe9ded42cea6b96f5fbce3dfe938cad71cc08e187cd124c82b\`
- glTF/GLB version: 2
- JSON chunk: valid
- BIN chunk: valid
- Buffer views: 7
- Accessors: 7
- Meshes: 1
- Skins: 1
- Joints: 51
- Nodes: 52

The artifact was independently opened with \`trimesh\`; it resolved one geometry with 6,766 vertices and 10,848 faces.

The GLB uses a neutral PBR preview material. Original PES shader/material sources are recorded but not converted:
- Shader: \`Basic_CNSR\`
- Diffuse: \`playersuit_bsm.dds\`
- Normal: \`playersuit_nrm.dds\`
- Specular: \`playersuit_spe.dds\`
- Roughness: \`playersuit_rgm.dds\`

The four same-directory DDS companions were header-validated at 1024x1024 with 11 mip levels. Formats: diffuse DXT1, normal DXT5, roughness DXT1, specular DXT1. Shader channel/colour-space semantics and original visual parity remain unverified.

## 6. Candidate selection and why this mesh was chosen

The path-agnostic census covered both \`dt32_x36.cpk\` and \`dt34_x36.cpk\`, selecting model/skeleton files by extension rather than folder labels. It structurally validated 1,694 MODEL v19 entries in dt32. dt34 contained 6,892 directory entries but no MODEL/FMDL/SKL files; its contents were DDS and BIN entries, so the earlier path-based count of “body” candidates in dt34 must not be treated as mesh geometry.

Other full-body rig-coverage outfit candidates found in dt32 include \`formalsuit.model\`, \`manager.model\`, and \`medical_staff.model\`. \`playersuit.model\` was selected for the first diagnostic because it has a single geometry/mesh, broad active full-body weights, exact SKL name/ancestor coverage, and same-directory material companions. The other candidates remain alternate candidates, not production assignments.

## 7. CI results

On commit \`02d8f69dfb57d3d234ffbceea88ed1bb39a4ab7a\`:
- PES18 path-agnostic model census + playersuit diagnostic GLB #43: SUCCESS — [Actions run](https://github.com/keeyx666/Native-Project/actions/runs/51615432569).
- Native unit tests #2789: SUCCESS — [Actions run](https://github.com/keeyx666/Native-Project/actions/runs/51615432471).

The workflow's final metadata-only census/diagnostic artifact:
- Artifact ID: \`17780895999\`
- SHA-256: \`78ca852305809d9dae2b4b22f28ff045d59e79b7de9b0f02ee7b9cfbc629036c\`

## 8. Production gates still open

1. Independently establish PES18 runtime render-parent/local-transform semantics, especially for the 33-root mesh palette and the 47-root full SKL.
2. Investigate \`dsk_deltoid_l/r\` helper-bone mismatch and other helper-bone outliers; retain source MODEL values until explained.
3. Decode and map the original Basic_CNSR material, texture colour spaces, UV/material slots, and DDS channels; the current GLB is neutral-material only.
4. Recover and validate matching face/head/hair/boots parts and prove attachment transforms before calling this a complete player.
5. Obtain a PES18 animation clip and verify posed deformation, root motion, and any required helper-bone behavior against independent source/runtime evidence.
6. Validate the GLB in the KeeyX Android/Filament renderer and on a physical Android device.
7. Only after those checks, create an identity-matched player registry assignment and a release-packaged production asset.

Until those gates pass, keep the current placeholder/fallback and do not register this diagnostic GLB as an authentic production player.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively mirrored from `KeeyX-PES-New`; its sources are the pinned direct PES18 Release CPK assets identified in the phase. The phase report and source-run artifact IDs are retained as provenance, not claimed as new target-branch results. Only the dedicated CI workflow runs on `KeeyX-Claude` can establish a fresh reproduction here. No source archive, extracted user game image, split archive, third-party patch, or unverified payload has been imported by this integration. The evidence remains diagnostic/read-only: it does not authorize production GLB/APK, player registry, roster, or career-save changes.
