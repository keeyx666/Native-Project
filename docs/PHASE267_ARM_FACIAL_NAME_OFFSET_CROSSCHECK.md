# PHASE267 — Arm and Facial Name-Offset Crosscheck (Artifact #34)

## Source and method
This review uses the decoded model files in CPK Inventory #34 artifact (ID 17309409963), not inferred values from prior summaries. For each model, the final header-delimited section was inspected as raw bytes. Big-endian 32-bit values at section-relative byte offsets 36 onward were compared with actual ASCII name starts.

## Arm models
The final name-bearing sections in `arm.model`, `arm_cap.model`, and `arm_half.model` show the same candidate base of 24 bytes:
- `arm.model` and `arm_cap.model`: 14 values at section offsets 36..88 resolve to 14 exact name starts at offsets 100..273.
- `arm_half.model`: 12 values at section offsets 36..80 resolve to 12 exact name starts at offsets 92..234.

Examples include `sk_upperarm_l`, `sk_forearm_l`, `sk_hand_l`, `sk_upperarm_r`, and `sk_forearm_r`. For each listed match, `section_start + 24 + stored_value` equals the observed start of the corresponding ASCII name.

The next BE words after the matched runs do not all resolve to name starts; they are not included as confirmed string offsets. No count or descriptor-field meaning is assigned from this limited inspection.

## Facial model
The final section of `facial.model` also contains a sequence of BE values at section offsets 36..92 that resolve with base 24 to 15 name starts. The first apparent printable run starts one byte before the likely name (`Vskf_orbicularisoculi_b_l`); the stored offset points to the `s` in `skf_orbicularisoculi_b_l`. Other matches include `skf_brow_o_l`, `skf_brow_i_l`, `skf_glabella`, `skf_eyelid_t_l`, and `skf_nose`.

This is a partial match set, not a complete facial name-table decode. The facial model contains additional strings elsewhere in the section, and their relationship to the candidate table is not yet established.

## Current interpretation
The repeated base-24 relationship is now observed in thigh models, arm models, and a subset of facial-model names. This supports a shared relative-string-offset convention in these particular metadata sections. It does not prove every integer in the sections is a string offset, nor that all model families share an identical record schema.

## Limits
No vertex/index layout, vertex attribute types, skin weights, bind-pose transforms, or renderer-ready mesh semantics are established. No GLB export or native renderer integration is approved by this evidence.

## Next checks
1. Build a dedicated cross-model scanner that records only exact name-start matches and keeps unmatched values visible as raw data.
2. Determine the facial table's full entry count and distinguish its name table from other string data.
3. Compare arm and thigh metadata headers without assuming identical field meanings.
