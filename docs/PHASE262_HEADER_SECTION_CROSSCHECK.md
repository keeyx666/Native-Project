# PHASE262 — Header-Delimited Section Cross-Check

## Source artifact
- PES2018 Release CPK Inventory #28
- Run: https://github.com/keeyx666/Native-Project/actions/runs/50488268107
- Artifact ID: 17310150755
- Source report: `reports/model-range-fingerprints.json`

## Observed candidate range structure
The six candidate offsets in the header divide each model into seven byte ranges (including the leading header range). Several small ranges have stable lengths across different model families:

- A 12-byte range appears repeatedly after the large main payload.
- Another 12-byte range follows it.
- A 76-byte range appears in arm and body/limb models; facial2d has a 72-byte candidate range in the analogous position.
- A later compact range is 112 bytes in the thigh models and 288 bytes in arm/arm_cap.
- The final range is variable and includes printable rig/material identifiers in several models.

Examples from the arm model:
- [99272, 99284): 12 bytes
- [99284, 99296): 12 bytes
- [99296, 99372): 76 bytes
- [99372, 99660): 288 bytes
- [99660, 99824): 164 bytes

Examples from thigh_short:
- [141964, 141976): 12 bytes
- [141976, 141988): 12 bytes
- [141988, 142064): 76 bytes
- [142064, 142176): 112 bytes
- [142176, 142336): 160 bytes

## Cross-model implications
The repeated small range sizes and structured low-entropy contents are stronger leads than the failed global stride heuristic. However, matching lengths do not prove matching meanings. Header offsets are still candidate boundaries, not a formally decoded section table.

## New diagnostic
Added `tools/pes_model/pes2018_model_section_crosscheck.py`. It reports every candidate range, byte hash, and same-ordinal hash groups across all model candidates. The CPK workflow now publishes `reports/model-section-crosscheck.json`.

## CI status
The workflow update is in commit `df3d37e71c3a6ac93e4e2eb6c468002af8be6143`. A new CI run was not visible at report time. The observations above are taken from the already completed #28 artifact, not from the new cross-check output.

## Interpretation limits
No candidate range is labeled as a vertex buffer, index buffer, submesh table, material table, or skinning table. Those semantics require structural decoding and independent validation. Production renderer integration remains blocked.
