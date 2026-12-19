# PHASE261 — CI #28 Candidate Stride Scan Review

## CI evidence
- Workflow: PES2018 Release CPK Inventory #28
- Run: https://github.com/keeyx666/Native-Project/actions/runs/50488268107
- Conclusion: success
- Artifact: `pes2018-cpk-inventory`
- Artifact ID: `17310150755`
- Artifact digest: `sha256:1fb3196b827695cfcf6077f9b9b1ec777d10bb77a56e68bbb4049096da6a5592`

## Results
The stride probe scanned eight decoded model payloads, testing candidate strides from 4 to 256 bytes.

The best-ranked candidates differ by model:
- arm / arm_cap: 240 bytes (normalized mean byte-lane entropy 0.742824 / 0.744414)
- arm_half: 252 bytes (0.699936)
- thigh_long: 256 bytes (0.697939)
- thigh_middle: 240 bytes (0.739843)
- thigh_short: 248 bytes (0.750593)
- facial: 240 bytes (0.756785)
- facial2d: 252 bytes (0.668517)

The ranking is not a consistent stride across related models. Scores remain relatively high and several different candidates rank close to one another. The current heuristic therefore does **not** identify a reliable record stride.

## Important methodological limitation
The probe measures byte-lane entropy for candidate fixed strides. Its ranking can be affected by payload length, record count, byte distribution, padding, and unrelated packed structures. The lowest score is only a heuristic ranking, not a statistical proof of record boundaries.

Do not interpret the listed candidates as vertex strides or mesh record sizes.

## Decision
No candidate stride is accepted. The next parser work must locate explicit section descriptors or independently cross-validate repeated structures across multiple models before assigning record semantics.

No GLB conversion or production renderer integration is made.

## Test status
CPK Inventory #28 succeeded. Native Unit Tests #317 was cancelled and is not counted as passing.
