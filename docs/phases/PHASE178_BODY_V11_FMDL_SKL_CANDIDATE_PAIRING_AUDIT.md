# KeeyX Phase 178 — Body v11 FMDL to SKL Candidate Pairing Audit

## Input and method

Inspected the uploaded New Body Global Model v11 archive directly (163 files, including 127 FMDL files and 7 SKL files). For each FMDL, decoded the embedded bone-name table and compared its unique names with the decoded SKL name sets. Candidate pairing is based on complete name coverage, not file proximity or array index.

## Results

- FMDL files inspected: 127/127.
- FMDL bone-name decode failures: 0.
- Every FMDL's embedded bone-name set is fully covered by at least one supplied SKL candidate: 127/127.
- The broad body.skl name set is a complete candidate for 96 FMDL files.
- Some smaller face/hand assets are covered by both their specialized SKL and body.skl because body.skl contains overlapping common bone names.
- Specialized exact-coverage candidates observed include face.skl for facial/eye/neck assets, hand_l.skl and hand_r.skl for hand/glove assets, and the referee SKLs for referee assets.

## Interpretation

This is a useful candidate-pairing result, but it is not proof that every FMDL should be bound to the single SKL with the highest overlap. The body skeleton is broad and naturally overlaps many smaller asset skeletons. Pair selection must consider the package manifest/context and each mesh's actual weighted bone usage, then resolve every active vertex influence through:

vertex local slot → mesh bone group entry → FMDL embedded bone index → bone name → selected SKL record.

## Not yet validated

- Per-mesh active influence mapping for all 127 FMDLs.
- Whether the selected SKL is the intended companion for every FMDL.
- Whether every active weighted bone has exactly one selected SKL record.
- Parent/hierarchy conversion for the FMDL model.
- Coordinate-basis conversion and model-space to glTF node-local transforms.
- Inverse-bind generation and animated deformation parity.
- FTEX pixel decoding and final material/texture binding.

No GLB was generated. No player model was assigned to Master League. No APK or .Xsave was modified.
