# PHASE337 — FACE All-Player Batch Failure Classification

Date: 2026-12-20  
Branch: `main`  
Source workflow: Face CPK Extraction Probe run `50582032595`  
Source artifact: `keeyx-all-player-face-batch-trial` (artifact `17347788522`)

## Scope

Re-opened the exact batch artifact and parsed `batch-summary.json`; this phase classifies the 27 blocked player samples by their recorded strict-decoder exception. No source CPK/MODEL bytes were changed, no prefix was removed, and no alternate decoder was guessed.

## Verified batch totals

| Status | Count |
|---|---:|
| FACE high-model samples | 29 |
| Trial GLBs exported | 2 |
| Blocked by strict decoder | 27 |
| Production-ready player models | 0 |

## Exact blocked-sample classification

| Recorded failure | Count | Player IDs |
|---|---:|---|
| WESYS wrapper is not at byte zero | 25 | 1102, 1628, 1631, 1971, 2120, 2131, 2311, 2337, 2349, 2379, 2828, 3800, 4502, 63614, 855, 865, 866, 892, 920, 922, 923, 924, 926, 928, 934 |
| WESYS zlib stream is not strictly complete | 2 | 1080, 2137 |

The two trial exports are player IDs `3214` and `881`. They remain trial FACE assets only.

## Interpretation

The batch is not blocked by 27 unrelated mesh-construction bugs. The artifact records one dominant format boundary issue: 25 files have the WESYS wrapper after byte zero. Two additional samples reach the strict WESYS decoder but fail complete-stream/EOF validation.

The 25 non-zero wrapper cases match the earlier prefix inventory distribution: 22 samples with a 4 KiB leading region and 3 with an 8 KiB leading region. This phase does not infer what those regions mean. The 2 incomplete-stream cases remain separate; they must not be "fixed" by trimming or padding data.

## Next actions

1. Keep the 25 prefixed samples in a separate wrapper-variant queue.
2. Keep players 1080 and 2137 in a strict zlib boundary/declared-size investigation queue.
3. Preserve players 3214 and 881 as known-good FACE geometry references only.
4. Continue full CPK inventory for Body Global torso candidates and shared player assets.
5. Resume full FACE batch export only when a documented decoder handles the observed wrapper variants and passes exact input-range, zlib EOF, declared-size, and geometry checks.
6. Do not register trial FACE GLBs as production player models.

## Integrity

This classification is derived from the artifact's recorded errors. It does not claim a production GLB batch, full-body model, or Android runtime integration. Original assets remain unchanged.
