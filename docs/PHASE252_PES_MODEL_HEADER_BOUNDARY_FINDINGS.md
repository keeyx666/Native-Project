# PHASE252 — PES MODEL Header Boundary Findings

## Evidence inspected
- Source artifact: CPK Inventory workflow #21
- Run: https://github.com/keeyx666/Native-Project/actions/runs/50487466569
- Artifact ID: 17309368552
- Eight decoded `.model` files were inspected from the downloaded artifact.

## Repeatable byte-level findings
Every inspected model begins with the eight-byte prefix `MODEL\0\0\0`. Interpreting the first 64 bytes as 16 big-endian 32-bit words yields six candidate boundary values at words 10–15. For all eight models:
- Candidate values are monotonically increasing.
- Every candidate value is within the decoded file size.
- The same candidate values are shared by `arm.model` and `arm_cap.model`, but their SHA-256 hashes differ; equal size/header does not establish equal mesh content.

Selected observed values:
- `arm.model` / `arm_cap.model`: 1112, 99272, 99284, 99296, 99372, 99660 (file size 99824)
- `arm_half.model`: 996, 62696, 62708, 62720, 62796, 63048 (file size 63216)
- `thigh_long.model`: 568, 52252, 52264, 52276, 52352, 52464 (file size 52624)
- `thigh_middle.model`: 568, 84244, 84256, 84268, 84344, 84456 (file size 84624)
- `thigh_short.model`: 568, 141964, 141976, 141988, 142064, 142176 (file size 142336)

## Interpretation boundary
These values are candidate section boundaries only. The report does not assign meanings such as vertex buffer, index buffer, submesh table, or skinning data. No GLB conversion or renderer integration is authorized by this evidence alone.

## Reproducibility
Added `tools/pes_model/pes2018_model_header_bounds.py`. It checks the observed prefix, monotonicity, and in-file bounds, and explicitly preserves the unknown semantics. Workflow #21's Native Unit Tests #294 completed the JVM unit-test and cloud `.Xsave` validation steps successfully; post-job cleanup was still running at last check.
