# PHASE287 — DT CPK FACE DIF ↔ FACE MODEL Comparative Audit

## Scope and guardrails

Read-only comparison of the two fully decoded FACE model samples available in the PHASE286 probe artifact: player folders `3214` (CPK 068) and `881` (CPK 094). The target is the FACE-specific DIF-to-model relationship only. Body Global is out of scope.

No original CPK, XML, model, MTL, or DDS asset is modified. No model is exported to GLB. No semantic field names are assigned from numerical resemblance alone.

## Inputs and verified model decode

Source artifact: `keeyx-face-cpk-probe`, artifact ID `17340265341`, from Face CPK workflow run `50562796514`.

| Sample | Model | Compressed SHA-256 | Decoded bytes | Decoded SHA-256 |
|---|---|---|---:|---|
| 3214 / CPK 068 | `face_high_x360.model` | `5bbc7aaff076ae515dc085ae2e0cac837860a569709171c2f73b03647758e677` | 188,848 | `7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1` |
| 881 / CPK 094 | `face_high_x360.model` | `b5c2ea8ce6a703d79b149a654977a62085ab8051932e6462840237227a03dcb9` | 188,848 | `7fda26bc86b63a8c88f515e7e2b2c56b35068582429eb8d8a3845bc3b76f427f79` |

Both decode as WESYS-wrapped `MODEL` version 19 streams with exact declared/actual decoded length and zlib EOF. The recovered material section reports four slots for each sample: `face_phong`, `eyelash_mat`, `eyeocclusion_lambert`, and `head_phong`. This establishes the decoded model/material structure for these two samples, not a complete FACE model parser for all 29 packages.

The two decoded model payloads have the same length and broad header/section-count pattern but are not byte-identical. A byte comparison found 106,513 differing byte positions. This is consistent with player-specific model content and must not be collapsed into one shared model.

## DIF-to-model scalar comparison

Both corresponding `face.xml` files decode to XML containing one `<model>` declaration and one Base64 `<dif>` payload. Each DIF payload is 960 bytes, FACE v5, with 33 fixed-width records containing three big-endian float32 values each (99 scalar components per player).

An exploratory, read-only comparison scanned four-byte-aligned float32 words across each decoded model payload and compared them to the 99 DIF components:

| Comparison threshold | 3214 scalar components with at least one model-word match | 881 scalar components with at least one model-word match |
|---|---:|---:|
| Exact float equality | 0/99 | 0/99 |
| Absolute difference ≤ 1e-7 | 5/99 | 4/99 |
| Absolute difference ≤ 1e-5 | 46/99 | 41/99 |
| Absolute difference ≤ 1e-3 | 99/99 | 99/99 |

The loose 1e-3 result is not evidence of a mapping: the DIF values are small-magnitude values, so a broad tolerance produces non-discriminating matches. Exact scalar equality was not observed in this scan. The scan also does not account for possible model substreams, packed/quantized representations, transforms, index indirection, or conversion rules.

## Findings

1. The two target FACE models can be completely decompressed and their material sections recovered.
2. Both corresponding DIF payloads independently pass the PHASE285 bounded FACE v5 structural validator.
3. The 33 DIF triplets have not yet been semantically paired with a model section, vertex stream, mesh, material, or named attribute.
4. Direct exact float32 equality against all four-byte-aligned model words does not establish a relationship.
5. No interpretation is assigned to DIF header words, triplet slots, or the six repeated fixed blocks.

## Next audit gate

Before claiming a DIF-to-model mapping, implement and validate a bounded FACE model section/stream inventory that records, for every section, its byte range, declared counts, element width, stride, and decode status. Then test candidate relationships across both 3214 and 881 and additional fully decodable FACE samples. A candidate mapping must be reproducible across samples and survive negative/control comparisons; proximity-only matches are insufficient.

The 27 other FACE model streams remain incomplete or otherwise unavailable to the current full model/material probe. Resolving those WESYS stream boundaries is a prerequisite for broad 29-sample validation.

## Gate status

- DIF container validation: **PASS** for the previously audited 29/29 samples (PHASE285/286).
- Full FACE model decode/material recovery: **PASS** for 2/29 samples in the current probe.
- DIF-to-model semantic mapping: **NOT PROVEN**.
- Original asset integrity: **read-only; unchanged by this phase**.
- GLB export: **BLOCKED** pending full validation.
- Branch: `main`; PR #3 is not merged.
