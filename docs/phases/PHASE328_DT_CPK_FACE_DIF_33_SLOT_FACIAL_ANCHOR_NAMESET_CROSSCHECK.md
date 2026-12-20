# PHASE328 — DT CPK FACE DIF 33-Slot Facial Anchor Name-Set Crosscheck

## Scope

Continue the FACE-only audit using the 29-player DIF probe and the two strictly complete FACE-high MODEL v19 samples. Compare the 33-record DIF block with the public PES facial-rig position list and the model's section-5 bone-name table.

- Body Global is excluded.
- All source CPK, XML, DIF, MODEL, MTL, and DDS bytes remain unchanged.
- The 27 incomplete/unsupported FACE-high streams remain rejected.
- No field decoder, runtime integration, or GLB export is enabled.

## Independent reference

The community-maintained PES FMDL issue includes a numbered list titled “Block 2 (the skf bones positions) - face_diff.bin”. It enumerates facial anchors for brows, eye structures, eyelids, nose, cheeks, lips, jaw, and chin. The list explicitly includes right eye and left eye at positions 7 and 8, but the published numbering skips item 17.

Reference:
- https://github.com/the4chancup/pes-fmdl-blender/issues/1 (Hazuki-san comment, 27 Jan 2022; Block 2 facial-position list).

This is community reverse-engineering documentation, not an official Konami specification. The missing item and complete order must therefore be treated cautiously.

## Section-5 name population

Both complete samples, CPK 068/player 3214 and CPK 094/player 881, resolve the same 40 unique section-5 names:

- 9 non-skf names for the head/neck/clavicle region.
- 31 names beginning with skf_, representing the facial-rig name set.
- Neither skf_eye_r nor skf_eye_l is present in the 40-name table.

The 31 skf names are identical between the two complete samples.

## Reference-name set reconciliation

The community list contains 32 explicitly named entries because its numbering omits item 17. Comparing that explicit set with the union of the 31 section-5 skf names and the two separately identified eye anchors gives:

- Explicit names in community list: 32.
- Expected union: 33 names (31 section-5 skf names + skf_eye_r + skf_eye_l).
- Extra community names not present in the union: 0.
- Names missing from the explicit community list: exactly 1 — skf_cheek_r.
- Both complete model samples produce the same result.

The omitted number 17 and the set difference are consistent with skf_cheek_r being the missing name. However, set closure does not independently prove the exact slot or position of that missing entry. The audit deliberately retains slot 17 as unresolved rather than inserting a guessed name into the ordered mapping.

## DIF slot-order crosscheck

The public list places right eye and left eye at positions 7 and 8 (one-based). The independent fixed-offset implementation from PHASE327 reads right-eye position at 0x150 and left-eye position at 0x160.

Within the X360 repeated DIF table:

- Table start: 0x0F0.
- Record width: 16 bytes.
- 0x150 is zero-based record slot 6 (one-based position 7).
- 0x160 is zero-based record slot 7 (one-based position 8).

These offsets and the community list's right/left eye order agree exactly. The X360 DIF values at both offsets also match the first three big-endian float32 values of those repeated records, with the established zero uint32 tails.

This provides a second, independent cross-reference for the eye positions and supports interpreting the 33-record block as facial anchor/position data rather than a 33-entry copy of the model's bone palette.

## Limits

- The two complete FACE-high models have identical section-5 facial name sets, but only two models pass the strict WESYS/MODEL v19 gate.
- The community reference is not a formal schema.
- The published list omits item 17. The missing name skf_cheek_r is identified by set closure, but its exact record index is not established.
- Only the right/left eye slots have a direct offset cross-reference in this phase.
- The remaining record-to-name order is a candidate mapping, not a proven decoder schema.
- No coordinate-space conversion, bone-matrix interpretation, or deformation behavior is inferred.

## Result

1. The 33-slot facial-anchor interpretation is strongly supported by the matching 31 section-5 skf names plus two external eye anchors.
2. The right/left eye positions map to slots 6 and 7 (zero-based) in the repeated DIF table.
3. The only missing name in the community list's set is skf_cheek_r, corresponding to its skipped item number 17; the slot assignment remains unresolved.
4. The previous hypothesis that the 33 DIF records correspond one-to-one with the 33-entry face mesh bone palette is not supported as a general interpretation.
5. The remaining record-to-name mapping must stay provisional until independently cross-checked.

## Gate status

- 2/2 complete FACE-high models have identical 31-name facial-rig sets: **PASS**.
- 32 explicit community names reconcile with 31 section-5 facial names plus two eye anchors except one omitted name: **PASS**.
- Omitted name identified by set closure as skf_cheek_r: **SUPPORTED; SLOT UNRESOLVED**.
- Right/left eye order at DIF slots 6/7: **CROSS-CHECKED**.
- Full ordered 33-record decoder schema: **NOT PROVEN**.
- Production DIF decoder use: **NOT AUTHORIZED**.
- GLB export: **BLOCKED** pending complete ordered mapping, X360 transform-space proof, deformation validation, and final material/visual validation.
- Original assets: **UNCHANGED**.
- PR #3: untouched and unmerged.

## Reproducibility

Added:
- tools/pes_model/dt_cpk_face_dif_facial_anchor_name_crosscheck.py
- tools/pes_model/tests/test_dt_cpk_face_dif_facial_anchor_name_crosscheck.py
- .github/workflows/face-dif-facial-anchor-name-tests.yml

The local read-only run against the archived probe accepted 2 complete paired models and rejected 27 incomplete/unsupported pairs. Both accepted models yielded the same name-set reconciliation and eye-slot indices. The three synthetic regression tests passed in GitHub Actions workflow run #1 (run ID 50574060656): **success**. The test workflow verifies name-set closure and slot-list invariants; it is not a game-runtime test.

## Next gate

Validate the remaining candidate record order against independent face-rig data, prioritizing the missing cheek anchor and the cheek/nasolabial region. Keep all unverified slots unnamed. Do not convert the PC tool's native-endian data path into X360 production code without explicit big-endian and coordinate-space validation.
