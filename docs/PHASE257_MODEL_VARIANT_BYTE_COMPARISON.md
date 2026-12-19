# PHASE257 — Related MODEL Variant Byte Comparison

## Source
- CI artifact: PES2018 Release CPK Inventory #25
- Run: https://github.com/keeyx666/Native-Project/actions/runs/50487881425
- Files: decoded `arm.model` and `arm_cap.model`

## Method
Compared the candidate main-payload range from header offsets 1112 through 99272 in fixed 16-byte blocks. This is a byte-level comparison only.

## Observed result
- Both payloads are 98,160 bytes.
- 6,135 complete 16-byte blocks were compared.
- 5,376 blocks were byte-identical.
- 759 blocks differed.
- Identical-block ratio: approximately 87.63%.
- Differing blocks occur in 261 separated runs.
- The two payload SHA-256 values differ.

## Interpretation
The two model files share substantial byte-level structure but are not duplicates. Differences are distributed through the payload rather than confined to one single contiguous patch.

This does not establish that the files are the same mesh with a small edit, nor does it reveal what any changed bytes represent. It is not evidence of vertex coordinates, topology, material assignment, or skinning.

## Automation
Added `tools/pes_model/pes2018_model_pair_diff.py` and connected it to the CPK inventory workflow. Future artifacts will include `reports/model-pair-diff.json`.

## Next validation
Compare candidate subranges and determine whether repeated fixed-width records or bounded index-like sequences can be independently validated. Do not infer a record schema from block similarity alone.
