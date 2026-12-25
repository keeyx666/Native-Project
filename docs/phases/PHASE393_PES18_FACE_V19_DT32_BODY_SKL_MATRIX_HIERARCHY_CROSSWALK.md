# PHASE393 — PES18 FACE MODEL v19 / dt32 body.skl Matrix and Hierarchy Crosswalk

Date: 25 December 2026  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-PES-New  
Status: read-only forensic audit; production gates remain closed

## Objective

Continue from the verified PES18 content.rar face payload sample without repeating the archive/983-child-CPK TOC audit or re-running the 100013 extraction. The target is the already-decoded face_high_x360.model for player path:

common/character0/model/character/face/real/100013/face_high_x360.model

This phase inspects the MODEL v19 embedded 40-name palette, Section 0 transform records, Section 0 local-to-global bone maps, Section 4 mesh references, and the already-validated exact-release dt32 body.skl audit. It does not create or modify any production player asset.

## Pinned source evidence

### FACE MODEL v19

- Parent face CPK path: common/character0/model/character/face/real/100013.cpk
- Parent face CPK size: 1,632,352 bytes
- Parent face CPK SHA-256: b30bf2080e0ea3659d040c933530a96076a91d991e5bd07cc1bdc64a5f4d76c6
- Parent CPK File CRC: expected and actual 41ABF5ED (matched)
- Selected model path: common/character0/model/character/face/real/100013/face_high_x360.model
- CPK stored/extract size: 134,714 bytes
- Decoded MODEL size: 194,928 bytes
- Decoded MODEL SHA-256: e30a5f06f374115eb9fb6bd4b4c416a82a2b620ec6cace98b38b683da6b3ceb5
- Header: MODEL, version 19, 11 root sections

The six-file structural workflow used the existing sample artifact ID 17834145373, verified its ZIP SHA-256 81d5720f4361377711d365431dfeba693ebb9c4c2778b341a0485adf156a9993, and completed successfully on branch KeeyX-PES-New at commit 4337380338ed061f0d887a66c9a47b31c485900a (Actions run 51748106210). Its structural report accepted five of six sample MODELs; face_high_x360.model is accepted. oral_x360.model is the one rejected/unsupported sample. The face model has four geometry records and four mesh records; all four geometry skinning descriptors are complete and every vertex's active weight sum is exactly 1.0 in the audited report. The geometry counts are 1,374 / 134 / 40 / 710 vertices and 2,690 / 104 / 46 / 1,158 triangles respectively.

### Exact-release dt32 body.skl

Source: dt32_x36.cpk, path common/character1/model/character/body/body.skl.

- CPK SHA-256: 4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b
- WESYS wrapper size: 3,246 bytes
- WESYS wrapper SHA-256: 114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e
- Decoded payload size: 5,240 bytes
- Decoded payload SHA-256: e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a
- Header: big-endian magic 12, 76 records, 56 bytes per record
- Parser validation: unique names, in-range parent indexes, acyclic parent graph, finite 12-float records; 47 root records

The crosswalk tool pins both body.skl SHA-256 values above. It rejects a different skeleton audit instead of silently comparing against another release or rig.

## MODEL v19 parser and section findings

The decoded MODEL has 11 root section pointers. The section record headers observed at the selected sample are:

| Section | Record count | Record width | Observed interpretation |
|---:|---:|---:|---|
| 0 | 5 | 4 | Five child-array pointers; first child is 40 type-7 matrices; four other children are type-1 global bone-index lists |
| 1 | 4 | 20 | Four geometry records and associated buffers |
| 2 | 5 | 8 | Offset-linked strings; labels include face_eyelash_alp, 45405_eye_occlusion, 45405_face_color, 45405_face_normal, head_normal_default |
| 3 | 6 | 28 | Six identical records, each observed as seven big-endian words [0, 0, 0, 2, 2, 2, 0]; semantics not assigned |
| 4 | 4 | 24 | Four mesh records; each resolves to a geometry and a Section 0 bone-group pointer |
| 5 | 40 | 4 | Forty unique bone-name string offsets |
| 6 | 4 | 4 | Offset-linked labels face_phong, eyelash_mat, eyeocclusion_lambert, head_phong |
| 7 | 2 | 4 | Two pointers to opaque numeric blocks of 32 and 16 bytes; semantics not assigned |
| 8 | 0 | 4 | Empty array in this sample |
| 9 | 0 | 4 | Empty array in this sample |
| 10 | 0 | 16 | Empty array in this sample |

### Section 0 matrices

- The first Section 0 child contains 40 entries, each declared as type=7, count=1, with a 48-byte / twelve-float32 big-endian payload.
- The 40 matrix records are index-aligned by count with the 40 Section 5 bone names.
- All 40 matrices are finite.
- Under the tested 3x4 representation, all 40 upper-left 3x3 bases pass the proper-orthonormal check: maximum row-norm deviation 7.3921e-8, maximum absolute row dot product 8.7777e-8, determinant range 0.9999998522 to 1.0000000909.

These checks establish well-formed, rotation-like 3x3 bases. They do not identify the matrix semantic class or coordinate space.

### Section 0 palette maps and Section 4 mesh references

The other four Section 0 child arrays carry type-1 16-bit global-bone ID lists of sizes 33, 9, 9, and 10. Each of the four Section 4 mesh records resolves to one of these group arrays. The resolved mesh-local palettes and the skinning report agree:

| Mesh | Local palette size | Role evidenced by the names (descriptive only) |
|---:|---:|---|
| 0 | 33 | Face deformation palette plus head/neck references |
| 1 | 9 | Eye/eyelid/cheek subset plus head |
| 2 | 9 | Same nine-name subset as mesh 1 |
| 3 | 10 | Jaw, neck/head/chest and dsk_* structural subset |

The parser validates active local influence indexes against the selected mesh group and resolves those local IDs to the Section 5 global names. This is a mesh palette / influence mapping, not a parent-child relationship.

## Face palette comparison with dt32 body.skl

Of the 40 FACE palette names, nine occur in the exact 76-record body.skl name table; 31 do not. The missing names are the FACE-specific skf_* deformation joints. The name overlap is not full rig compatibility.

| FACE palette index | Bone | body.skl record | body.skl parent | Max bidirectional identity error under candidate affine test |
|---:|---|---:|---|---:|
| 0 | sk_chest | 3 | sk_belly (record 0) | 4.51e-7 |
| 1 | sk_neck | 6 | sk_chest (record 3) | 4.97e-7 |
| 2 | sk_head | 11 | sk_neck (record 6) | 2.60e-6 |
| 3 | dsk_clavicle_l | 39 | root (-1) | 7.00e-7 |
| 4 | dsk_clavicle_r | 40 | root (-1) | 7.54e-7 |
| 5 | dsk_collar_l | 37 | root (-1) | 3.43e-7 |
| 6 | dsk_collar_r | 38 | root (-1) | 9.93e-7 |
| 7 | dsk_neckback | 35 | root (-1) | 3.60e-5 |
| 8 | dsk_scm | 36 | root (-1) | 4.16e-7 |

### Matrix reciprocity finding — candidate only

For this diagnostic only, the 12 floats are tested as a row-major affine 3x4 record [R | t], with the 3x3 basis represented by its three rows and the offset in the fourth column. Only after both same-name bases pass the proper-orthonormal test is the candidate inverse calculated as [Rᵀ | -Rᵀt].

For all nine same-name pairs:

- FACE matrix versus the candidate inverse of the body.skl float payload agrees within the 1e-4 diagnostic tolerance.
- The reverse inverse comparison also agrees within the same tolerance.
- Both multiplication orders (FACE × body.skl and body.skl × FACE) are near identity.
- Maximum bidirectional identity error across the nine pairs is 3.5965741e-5; dsk_neckback is the largest residual. The other eight are no larger than 2.6003e-6.

This is a strong numerical correspondence between the same-name FACE and body.skl records under the tested affine convention. It does not prove that either payload is a bind pose or inverse-bind matrix. The source format's runtime multiplication convention, transform space, coordinate frame, and evaluation order remain unverified. The body.skl parser intentionally preserves its twelve float values as raw payload rather than assigning them a transform meaning.

## Hierarchy evidence and limits

The explicit parent indexes in body.skl yield the matching structural chain:

sk_belly → sk_chest → sk_neck → sk_head

The FACE palette contains sk_chest, sk_neck, and sk_head, but not their sk_belly ancestor. The six matched dsk_* records listed above have parent_index = -1 in body.skl. The 31 missing FACE skf_* names have no corresponding record in this body.skl table, so this source cannot supply their parent indexes.

The MODEL-side structures inspected here also do not establish facial parent links:

- Section 0 records transform and group/index data, not an observed parent-index table.
- Section 4 links meshes to local bone groups, not to parent bones.
- Section 5 is a name table, not a hierarchy table.
- Section 2 and Section 6 pointers resolve to strings.
- Section 3's six repeated records have no validated parent field.
- Section 7 contains two unclassified opaque blocks; their semantics remain open.

This is a bounded negative result for the inspected records, not proof that hierarchy data cannot exist elsewhere in the MODEL family or an animation/rig resource.

## Gate decision

Do not generate a FACE GLB, bind pose, inverse-bind array, player head/body attachment, or production Android asset from these findings. No production asset, roster entry, APK payload, GLB, or .Xsave data was changed.

Established:

- The 100013 FACE model is valid MODEL v19 under the audited parser.
- Its 40-name palette and 40 Section 0 matrices are structurally aligned.
- Four mesh-local palettes resolve through Section 0 and Section 4; weighted local influences pass the existing structural audit.
- Nine same-name structural records overlap with the exact dt32 body.skl name table.
- Those nine matrix pairs are numerically reciprocal under one tested 3x4 affine interpretation.

Still open:

- Face-specific parent hierarchy for the 31 skf_* joints.
- Semantic classification of both matrix payload families (local/model/world/bind/inverse-bind).
- Runtime coordinate space and row/column-vector convention.
- Transform composition order and complete face/body hierarchy evaluation.
- Animation channel, track, keyframe, interpolation, and timing mapping.
- Non-neutral animated deformation and renderer parity.

## Next bounded investigation

1. Keep the FACE data independent; do not synthesize missing facial parents from bone-name order, palette order, spatial proximity, or matrix similarity.
2. Continue read-only inspection of candidate rig/animation metadata and the still-opaque MODEL sections, using additional exact-release samples only when they can discriminate a hierarchy hypothesis.
3. Establish the engine's matrix multiplication and coordinate-space convention from an independent known transform or animation reference, not from numerical reciprocity alone.
4. Build an offline CPU deformation check only after explicit parent mapping and transform semantics are independently demonstrated; compare a known neutral and a known non-neutral pose before any production export is considered.

## Reproducibility

- Structural workflow: https://github.com/keeyx666/Native-Project/actions/runs/51748106210
- Structural audit artifact: 17833596647 (pes18-face-model-sample-structural-audit)
- Existing sample source artifact verified by that workflow: 17834145373
- Tool added by this phase: tools/pes_model/pes2018_face_model_body_skl_matrix_crosswalk.py
- Unit tests added by this phase: tools/pes_model/tests/test_pes2018_face_model_body_skl_matrix_crosswalk.py
