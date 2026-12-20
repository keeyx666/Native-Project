# PHASE271 — FACE MODEL Embedded WESYS Wrapper Boundary Investigation

## Scope

Read-only follow-up to PHASE270 using the 29-model artifact from Face CPK Extraction Probe run #50558126703. This investigation tests only observable byte boundaries and declared lengths. It does not infer an encryption scheme, decrypt data, brute-force transformations, or modify source assets.

## Source artifact

- Workflow: https://github.com/keeyx666/Native-Project/actions/runs/50558126703
- Artifact: `keeyx-face-cpk-probe`, ID `17338390006`
- Sample: 29 per-player `face_high_x360.model` files.

## Direct byte observations

The prior wrapper inventory searched for the literal `WESYS` marker and found:

- 2 models with marker at byte offset 3 (wrapper header starts at byte 0).
- 22 models with marker at byte offset 4099 (candidate wrapper header starts at byte 4096).
- 3 models with marker at byte offset 8195 (candidate wrapper header starts at byte 8192).

For the 25 offset cases, the three bytes immediately before the literal `WESYS` marker align the candidate 16-byte wrapper header so that bytes +4..+7 are `ESYS`, matching the WESYS header signature used by the two offset-zero examples.

All 29 first-16-byte prefixes are unique. The 25 offset cases therefore should not be described as a single confirmed alternate format based on prefix equality.

## Candidate WESYS header arithmetic

At candidate wrapper starts 4096 or 8192, the declared compressed-size field equals the full extracted file length minus 16 bytes, not the bytes remaining after the candidate wrapper header.

Consequently, the declared compressed size exceeds the actual bytes after the candidate header by exactly the preceding prefix length:

- candidate start 4096 → declared size exceeds candidate payload by 4096 bytes;
- candidate start 8192 → declared size exceeds candidate payload by 8192 bytes.

This is a reproducible arithmetic observation, not proof that the prefix is padding, encryption, or part of the compressed stream.

## Bounded decompression probe

Using only the bytes after the aligned candidate header as a zlib input:

- 23 of the 25 offset cases yield a partial decoded buffer beginning with `MODEL\0\0\0`, but the zlib stream does not reach EOF and the decoded length is shorter than the declared output length.
- 2 cases fail zlib decoding with invalid block/code-length errors.
- No partial result is accepted as a complete model and none is passed to the full MODEL parser.

The 2 offset-zero WESYS models previously identified as incomplete also remain incomplete under strict size/EOF checks. The other 2 offset-zero models remain valid under the existing strict decoder and MODEL v19 parser.

## Interpretation

The evidence supports a narrower hypothesis than "unknown file format":

1. At least 25 files contain a WESYS-looking header aligned at a 4 KiB or 8 KiB boundary.
2. The candidate header fields appear to count bytes from file origin rather than from the candidate wrapper origin.
3. The bytes after that candidate header are insufficient to complete the declared zlib stream under the current extracted-file boundary.
4. The cause is not yet established. Possibilities such as an outer per-file envelope, extraction boundary issue, chunked payload, or incomplete source data remain hypotheses only.

No encryption algorithm, key, decryption operation, or custom decoder is inferred or attempted.

## Next validation gates

- Compare nested CPK TOC stored/extracted sizes and file offsets against the exact extracted byte counts for the 25 cases.
- Inspect the CRI reader's extraction behavior and relevant package metadata to determine whether any outer file envelope is documented.
- Check whether the candidate prefix lengths and size arithmetic are consistent with a documented archive-level framing rule.
- Recover a complete source boundary before attempting strict decompression again.
- Only after complete decompression should MODEL section parsing and material mapping be retried.

## Integrity

No original asset modified. No guessed decoder or brute-force transform used. No Body Global reference. No GLB exported. Runtime and Android integration unchanged.
