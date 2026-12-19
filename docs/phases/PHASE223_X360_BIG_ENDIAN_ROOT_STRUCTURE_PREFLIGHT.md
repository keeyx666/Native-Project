# PHASE223 — X360 Big-Endian Root Structure Preflight

## Scope
Read-only validation of extracted `*.model` files from the `leeyx-body-v11` release CPK archives. This phase validates the WESYS wrapper (where recognized), zlib completion, MODEL header, top-level section table, and root record-array bounds. It does not decode nested bone matrices, mesh vertex streams, indices, materials, or export GLB.

## Workflow evidence
- Workflow run: https://github.com/keeyx666/Native-Project/actions/runs/50453804594
- Run ID: 50453804594
- Conclusion: success
- Structural report artifact: `keeyx-x360-structure-preflight`, artifact ID 17294869574
- Script: `tools/pes_model/x360_model_structure.py`

## Results
The extracted sample contained 89 model files:
- 30 reached `root_arrays_valid`.
- 59 did not pass the current wrapper/decompression gate:
  - 52 did not match the recognized 16-byte WESYS wrapper signature.
  - 4 zlib streams did not reach EOF.
  - 3 zlib decompression checks failed with checksum/stream errors.

The 30 root-valid files include both target face models:
- `3214/face_high_x360.model`
- `881/face_high_x360.model`

Both expose the expected big-endian MODEL header and all 11 top-level section record arrays within payload bounds. Each has 40 bone-name pointer records in section 5. This is a structural result only; it does not establish that all nested pointers, bone matrices, mesh data, or materials are valid.

The 30 root-valid files also include multiple hair models. Several other files for the same player IDs fail the wrapper recognition gate. A failure to match this WESYS wrapper is not proof that the source file is corrupt or encrypted; it may use another container variant or be a raw/other-format asset.

## Interpretation and limitations
1. The previous empty-array assumption was too strict. The revised probe accepts zero-count optional arrays when represented with a zero relative offset.
2. The preflight currently recognizes one WESYS wrapper layout. It must not classify unrecognized files as damaged.
3. Root record sizes are checked against the reference parser's declared section record shapes. Nested pointer semantics and mixed-endian vertex payloads still require separate validation.
4. No production decoder was changed. No GLB was generated and no visual validation was performed.

## Next gate
Build a nested big-endian record walker for sections 0, 1, 4, 5, and 6, beginning with face models 3214 and 881 plus the six recovered historical samples. Check every relative pointer, count, byte span, string terminator, bone matrix record, bone-group index, and mesh geometry reference before attempting vertex decoding.
