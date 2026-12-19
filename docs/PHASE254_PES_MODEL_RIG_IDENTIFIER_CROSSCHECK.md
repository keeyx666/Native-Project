# PHASE254 — PES MODEL Rig Identifier Cross-Check

## Source and method
- Source: decoded candidate files in CPK Inventory #21 artifact (ID 17309368552).
- Skeleton reference: `reports/body-skeleton.json` from the same artifact.
- Model identifier extraction: scan the final header-delimited range for printable ASCII identifiers beginning with `sk_`, `dsk_`, or `tip_sk_`.
- Comparison is exact string matching; no transform or skin-weight interpretation is performed.

## Exact matches observed

| Model | Rig identifiers found | Exact matches in body.skl |
|---|---|---|
| arm.model | dsk_elbow_l, dsk_elbow_r | 2 |
| arm_cap.model | dsk_elbow_l, dsk_elbow_r | 2 |
| arm_half.model | dsk_elbow_l | 1 |
| thigh_long.model | dsk_knee_l, dsk_knee_r | 2 |
| thigh_middle.model | dsk_knee_l, dsk_knee_r | 2 |
| thigh_short.model | dsk_knee_l, dsk_knee_r | 2 |
| facial.model | sk_head, sk_neck | 2 |
| facial2d.model | none detected | 0 |

All identifiers listed in the table are present as exact names among the 76 records in `body.skl`.

## What this establishes
- The extracted body/limb/facial model family contains explicit rig-related identifiers.
- Those identifiers are consistent with names in the extracted body skeleton.
- This is stronger evidence of shared rig naming than the earlier generic MODEL header checks.

## What it does not establish
- It does not prove that the model payload contains vertex skin weights.
- It does not identify vertex attribute formats, index topology, submesh layout, or material slots.
- It does not establish whether the listed names are attachment points, influence bones, or metadata labels.
- It does not establish global transform or inverse-bind conventions.
- It does not establish player identity mapping or runtime rendering correctness.

## Reproducibility
Added `tools/pes_model/pes2018_model_rig_name_scan.py` and connected it to the CPK inventory workflow. The latest workflow trigger is commit `8d55441a9ffef99fd743613d9f6d57234792f962`; its result must be checked before treating the new automated report as CI-verified.

## Next integration gate
Inspect candidate main payloads against independent mesh-format evidence and validate any discovered bone indices/weights against the 76-bone skeleton. Do not bind these models to the production renderer based on name matches alone.
