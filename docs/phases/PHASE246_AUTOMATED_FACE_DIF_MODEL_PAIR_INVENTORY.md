# PHASE246 — Automated FACE DIF/Model Pair Inventory

## Objective
Reduce manual sample selection and make the evidence boundary explicit. The extraction workflow now generates a machine-readable inventory of every extracted `face.xml` payload and the model files present beside it.

## Changes on main
- Added `tools/pes_model/x360_face_dif_pair_inventory.py`.
- Updated `.github/workflows/face-cpk-extraction.yml` to run the inventory after the big-endian structure preflight.
- The generated `report/face-dif-model-pairs.json` is included in the existing `keeyx-face-cpk-probe` workflow artifact.

## What the inventory records
- Base64 decode status for the first `dif` XML element.
- Decoded payload byte length, SHA-256, four-byte magic, and big-endian version field.
- Adjacent model filenames and file sizes.
- Structural-preflight status for each model when available.
- Aggregate counts for XML files, decoded DIFs, DIF+model co-presence, DIF-only cases, payload lengths, and unique DIF hashes.

## Safety of interpretation
This is a file-pair inventory only. Co-location in an extracted player folder does not prove that the DIF belongs to a particular model semantically. The script does not decode the repeated 33 records, assign bone/vertex names, alter assets, or authorize runtime use.

## Validation status
- Source changes committed to `main`.
- GitHub Actions run was triggered by the push:
  - Face CPK Extraction Probe: run 5, ID `50457929437`.
  - Native unit tests: run 193, ID `50457929496`.
- At the time this phase was written, both runs were still in progress. Their final conclusions must be checked from Actions before claiming success.

## Current research boundary
The prior controlled geometry/DIF covariation test used five paired player samples and was not statistically persuasive. This new inventory is intended to establish the actual number of additional paired samples available in the extracted archive before any further statistical test is attempted.

If the inventory still yields only a handful of valid pairs, the correct next step is to report the sample limitation, not to manufacture additional observations or overstate correlation. The full release includes other large assets, but their contents must be separately extracted and validated before they count as paired samples.
