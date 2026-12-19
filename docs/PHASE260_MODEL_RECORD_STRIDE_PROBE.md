# PHASE260 — Candidate Record-Stride Probe

## Change
Added `tools/pes_model/pes2018_model_stride_probe.py` and connected it to the PES2018 CPK inventory workflow.

## Method
For each decoded `.model` candidate main-payload range, the script evaluates candidate byte strides from 4 through 256 bytes. For each candidate stride, it measures normalized Shannon entropy independently for each byte lane across complete records. It reports the lowest-entropy candidates and the number of lanes with normalized entropy below 0.35.

## Interpretation limits
This is a screening heuristic only:
- Low-entropy lanes can be padding, flags, constants, IDs, or structured numeric fields.
- A low score does not prove the stride is a vertex-record size.
- A high score does not rule out a valid record stride.
- The probe does not decode positions, normals, UVs, indices, submeshes, material slots, or skinning.

No stride will be accepted as a schema until an independent decoder can parse the same candidate layout consistently across related assets and validate counts, ranges, and cross-references.

## CI status
The workflow was updated in commit `bfeafa28c3b89a4c63db05b47ee87a8023f2387b`. A run associated with this commit was not yet returned when this report was written. No result is claimed for this new probe.

## Current gate
Keep model conversion and runtime renderer integration blocked pending independently verified geometry and skinning semantics.
