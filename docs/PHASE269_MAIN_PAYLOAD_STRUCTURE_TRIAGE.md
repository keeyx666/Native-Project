# PHASE269 — Conservative Main-Payload Structure Triage

## Source artifact and reproducibility

Inspected decoded model files and reports from CPK Inventory #40:
- Workflow: https://github.com/keeyx666/Native-Project/actions/runs/50489480848
- Artifact ID: `17310272117`
- Relevant reports: `model-payload-probe.json`, `model-stride-probe.json`, `model-u16-run-scan.json`, `model-header-bounds.json`, and `model-range-fingerprints.json`.

The model payload start/end values used here are the first two candidate header boundaries (header words 10 and 11). They remain observed boundaries, not semantically decoded section descriptors.

## Confirmed observations

1. Main payload sizes differ across model families: arm/arm_cap 98,160 bytes; arm_half 61,700 bytes; thigh_long 51,684 bytes; thigh_middle 83,676 bytes; thigh_short 141,396 bytes; facial 139,? bytes (see artifact report for exact value).
2. The stride heuristic scans candidate strides 4–256 and ranks byte-lane entropy. The top candidates vary by model (for example, arm: 240; arm_half: 252; thigh_long: 256; thigh_middle: 240; thigh_short: 248; facial: 240; facial2d: 252). The score is not a stable schema proof.
3. The u16 monotonic-run scan finds no qualifying monotonic runs in the three thigh payloads.
4. Raw float interpretations are ambiguous. Big-endian float decoding yields finite values in the sampled payloads, but many initial values are subnormal and the same bytes also admit plausible integer interpretations. Plausibility alone cannot identify vertex coordinates.
5. Arm and arm_cap payloads have very high byte similarity, but differences and similarity alone do not establish which bytes encode positions, normals, indices, or skinning.
6. Header-delimited trailing ranges contain low-entropy and string-bearing regions, but their roles remain unassigned except for the counted bone-name string-offset table convention documented in PHASE268.

## Interpretation boundary

No vertex count, vertex stride, attribute layout, index buffer, material binding, skin-weight encoding, or bind-pose mapping is established by these probes. Do not emit GLB geometry or wire this payload into a renderer based on these statistics. The 76-bone skeleton and PHASE268 name tables are useful rig metadata, but do not prove that model vertices are weighted to that rig.

## Next discriminating work

Prioritize cross-file hypotheses that can be falsified:
- inspect all model families for shared descriptor patterns and explicit count/offset pairs;
- test candidate offsets against payload boundaries and alignment without assigning meanings from numeric plausibility alone;
- compare corresponding arm variants and thigh variants at byte-range level to isolate invariant descriptors from changed payload blocks;
- seek independent corroboration from material/texture references or another known PES model parser before assigning vertex/index semantics.

Record negative results as such. A candidate stride or float interpretation must not be promoted to a decoded format without independent structural validation.
