# PHASE331 — DT CPK FACE v19 Skin, Bind-Pose, and Hierarchy Evidence

Date: 2026-12-20  
Branch: `main`  
Source commit under audit: `87824b473ec12610a697977e742d482732bd84f3`  
FACE extraction workflow: [Run #69](https://github.com/keeyx666/Native-Project/actions/runs/50578993097)  
Native unit tests: [Run #720](https://github.com/keeyx666/Native-Project/actions/runs/50578993115)

## Scope and preservation

This phase continues the DT CPK FACE v19 audit only. It does not use Body Global, Body v11, or another body rig as a FACE hierarchy reference. Source CPK, WESYS, MODEL, DIF, XML, MTL, texture, and mesh bytes remain read-only. No GLB was exported.

## Verified skin-group and vertex-weight evidence

The FACE v19 skin-group audit strictly accepted two complete samples:

- CPK 068 / player 3214
- CPK 094 / player 881

The other 27 FACE model entries were rejected as incomplete or unsupported by the strict v19 parser; they are not counted as validated samples.

For both accepted samples:

- Four mesh-local bone groups resolve through the global section-5 bone-name table.
- Group sizes are 33, 9, 9, and 10.
- Every active local bone index is inside its mesh-local group.
- Every vertex's four skin-weight lanes sum to 1 within 1e-4.
- All 40 section-0 type-7 transform records are finite.
- Transform 3x3 bases pass the audited orthonormal/proper-rotation tolerance.

Observed mesh group active-index maxima were 32, 8, 8, and 9 respectively. Across the two samples, the transform matrix records compared by index had 9 exact matches and 31 differences.

These results validate the audited palette/index/weight relationships for the two complete samples. They do not establish parent-child hierarchy or independently prove a complete world-space bind pose.

## Bind-pose evidence and limits

The separate inverse-matrix/weighted-centroid crosscheck found close alignment for the 31 named facial `skf_` bones in both accepted samples:

- Player 3214 RMS: 0.0102473987; no random name permutation among 1,000 controls was as good or better.
- Player 881 RMS: 0.00995252785; no random name permutation among 1,000 controls was as good or better.

This is strong evidence that the audited matrix translation convention is related to the named facial-bone weighted centroids. It is not, by itself, a complete bind-pose proof: the exact hierarchy, mesh-space/world-space relationship, and all transform composition semantics remain unresolved.

## Additional root-section inspection

A read-only inspection of the remaining root sections in both complete samples found:

- Section 2 contains five offset-linked printable strings associated with material/annotation naming, not a parent-index table.
- Section 3 contains six repeated 28-byte records with the same observed word pattern in both samples; no parent-child field has been established from them.
- Section 7 contains two offset-linked opaque metadata blocks. Their semantics are not assigned.
- Sections 8, 9, and 10 have no records in these samples.

No explicit parent-index field was identified in these inspected structures. This is a bounded negative finding, not proof that no hierarchy exists elsewhere in the format or package.

The extracted FACE probe contains no standalone `.skl` or `.fmdl` file. Therefore the hierarchy source has not yet been found in the inspected FACE package subset.

## Decision

**GLB skin export remains unauthorized.** Do not synthesize parent indices from bone-name order, palette order, spatial proximity, matrix similarity, or Body Global.

## Next audit

Continue within the DT CPK asset set to locate any FACE-matching skeleton/rig hierarchy resource or additional model section that explicitly carries parent relationships. Accept a candidate only when it can be linked to the FACE samples by independently verifiable names, indices, and structural evidence. Then validate the complete bind-pose composition before attempting a FACE-only GLB trial.
