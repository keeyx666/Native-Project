# PHASE281 — Partial FACE MODEL Material-Section Availability Probe

## Scope

Test whether incomplete WESYS-decoded FACE MODEL buffers contain enough bytes to safely read the section-4 mesh array and section-6 material-name array. This is a bounded structural probe only. It does not treat a partial zlib output as a valid model and does not attempt to reconstruct missing bytes.

Source:
- Face CPK artifact: `keeyx-face-cpk-probe`, ID `17339101212`
- The artifact contains the 29 raw-extracted face model files and their wrapper inventory.

## Direct analysis result

All 29 face models have an aligned WESYS header and produce a buffer beginning with MODEL magic after standard zlib processing or a bounded partial read.

The section table and its 11 relative pointers are present, allowing the probe to calculate the absolute section-4 and section-6 header addresses. However:

- 2 models (player folders `3214` and `881`) have complete zlib streams and fully bounded section-4/section-6 arrays.
- The remaining 27 do not contain the section-4 or section-6 array headers in their available decoded buffers.
- For those 27, the section-4 header is at least 966 bytes beyond the available decoded buffer; the section-6 header is at least 2082 bytes beyond it.
- The two zlib-error cases (folders `1631` and `4502`) also stop far before the required material arrays.
- No additional mesh-to-material pointer mapping can be recovered safely from the partial outputs.

The two complete models retain the previously validated four-mesh mapping. No mapping is inferred for the other 27.

## Interpretation

The failure is not merely that the final zlib checksum/EOF marker is missing. In the incomplete cases, the decoded output stops before the actual mesh and material-name section headers that are needed for material-pointer resolution. The model header's section pointers identify where those arrays should be, but the referenced bytes are not present in the partial output.

PHASE282 separately tested and rejected the narrow idea that the leading region can simply be prepended to the post-header zlib payload: all 25 offset cases fail the zlib header check when concatenated in that order.

This means a parser cannot safely recover the missing mesh/material table by relaxing only the zlib EOF check. A partial buffer may contain a valid MODEL prefix and a valid section table while still omitting the sections required for mesh/material binding.

## Automation added

Added:
- `tools/pes_model/dt_cpk_partial_model_material_probe.py`
- `tools/pes_model/tests/test_dt_cpk_partial_model_material_probe.py`

The probe:
1. locates the aligned WESYS header anywhere in the file;
2. performs bounded chunked zlib decoding while preserving any output produced before an error;
3. checks MODEL v19 magic and the 11-entry section table;
4. independently bounds-checks section 4 and section 6;
5. resolves material names and mesh pointers only if all referenced bytes are present;
6. reports partial-stream table recovery separately from fully valid model status.

The workflow includes synthetic tests for a complete model, truncated section data, and an incomplete zlib stream whose table bytes remain available.

The probe completed successfully in:
https://github.com/keeyx666/Native-Project/actions/runs/50560866033

The generated `dt-cpk-partial-model-material-probe.json` confirms:
- 29 models scanned;
- 2 complete streams with recoverable material sections;
- 25 incomplete streams and 2 zlib errors;
- 27 material tables unavailable;
- 0 partial-stream material-table recoveries;
- 2 fully valid models.

All four synthetic regression tests passed, including rejection of an out-of-section material pointer.

## Gate status

- Full MODEL validity: 2/29.
- Section-4/section-6 material table availability: 2/29.
- Partial stream material-table recoveries: 0.
- Full face texture set readiness: 0/29.
- GLB export: blocked.

## Integrity

No source asset modified. No zlib tail synthesized. No prefix stripped. No missing section bytes reconstructed. No Body Global reference. No GLB exported.
