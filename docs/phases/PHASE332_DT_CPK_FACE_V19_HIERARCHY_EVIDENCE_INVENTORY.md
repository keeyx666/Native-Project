# PHASE332 — DT CPK FACE v19 Bone/Transform Evidence Inventory

**Status:** completed — structural inventory only  
**Branch:** `main`  
**Workflow:** [Run #55](https://github.com/keeyx666/Native-Project/actions/runs/50577550875)  
**Run ID:** `50577550875`  
**Commit under test:** `75c9002c4f4835c9fa08de3993dd88038f222345`  
**Artifact:** `keeyx-face-cpk-probe` (`17346460753`)

## Scope

Read-only, FACE-only inspection of the strict WESYS/MODEL v19 payloads. This phase inventories the section-5 bone-name table and section-0 transform records. It does not use Body Global, Body v11, or another body model as a reference. Original CPK, MODEL, DIF, XML, texture, and skeleton source bytes remain unchanged.

## Workflow verification

Run #55 completed successfully. All 37 numbered workflow steps completed with success, including the new hierarchy-evidence regression tests and real-data inventory. The structural validation report and extraction manifest/selected-assets artifacts were uploaded.

## Real-data findings

- 29 FACE `face_high_x360.model` candidates were considered.
- 2 complete models were accepted by the strict parser: player IDs `3214` (CPK 068) and `881` (CPK 094).
- 27 candidates remained rejected or incomplete; they are not promoted to valid samples.
- Both accepted models contain 11 root sections.
- Each has a section-5 bone-name table with 40 entries and a section-0 transform array with 40 type-7 records; each transform record contains 12 float values.
- The 40 names and 40 matrix records have matching counts in each accepted sample.
- Bone-name ordering is identical between the two accepted samples.
- At the same matrix indices, 9 of 40 matrix records are byte-identical and 31 differ.
- The parsed name records are string-relative offsets. The parsed transform records are 12-float records.
- No parent-index field is established by these parsed name or transform records.

## Hierarchy decision

**Hierarchy remains unresolved.** No parent-child relationships are proven by the audited section-5 name table or section-0 transform array. Do not synthesize parent indices from bone names, palette order, matrix order, or spatial proximity. This finding does not rule out hierarchy data in another MODEL section or an external skeleton asset.

The separate inverse-matrix/weighted-centroid diagnostic remains supporting evidence only: the two accepted samples showed low inverse-matrix translation residuals (approximately 0.01025 and 0.00995), while direct fourth-column residuals were approximately 1.564. The sample count is still only two and this does not establish hierarchy or authorize a production decoder.

The separate DIF same-name anchor/centroid diagnostic did not consistently outperform randomized pairing. Do not treat the same-name DIF-to-centroid interpretation as established.

## Gate / next work

- **Allowed:** continue read-only FACE DT CPK investigation; locate and independently validate explicit parent/index data in other FACE sections or associated FACE skeleton assets; expand the strict complete-sample set.
- **Not allowed yet:** infer hierarchy, ship a production skeleton decoder, transform or rewrite source assets, or export a production GLB.
- Keep FACE independent from Body Global throughout subsequent phases.

## Reproducibility

The workflow artifact includes `dt-cpk-face-v19-hierarchy-evidence-inventory.json`, the inverse-matrix crosscheck, DIF diagnostic, material-pointer provenance, texture readiness report, extracted selected FACE assets, and nested source CPK samples. Artifact SHA-256: `af4b0e98ebf7c5618f810ef1e9047e2a2179d1349ed9c79b31f2b709fc7efd79`.
