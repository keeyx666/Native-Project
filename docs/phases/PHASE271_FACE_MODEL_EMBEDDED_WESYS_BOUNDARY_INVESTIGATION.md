# PHASE271 — FACE MODEL Embedded WESYS Wrapper Boundary Investigation

## Scope

Read-only follow-up to PHASE270 using the 29-model artifact from Face CPK Extraction Probe run #50558126703. This investigation tests only observable byte boundaries and declared lengths. It does not infer an encryption scheme, decrypt data, brute-force transformations, or modify source assets.

## Source artifacts

- Initial byte-inspection workflow: https://github.com/keeyx666/Native-Project/actions/runs/50558126703
- Initial artifact: `keeyx-face-cpk-probe`, ID `17338390006`
- Confirmatory wrapper-classifier workflow: https://github.com/keeyx666/Native-Project/actions/runs/50558282523
- Confirmatory artifact: `keeyx-face-cpk-probe`, ID `17337644155`
- Sample: 29 per-player `face_high_x360.model` files.
- Confirmatory workflow completed successfully; the wrapper classifier and all extraction/report upload steps succeeded.

## Direct byte observations

The prior wrapper inventory searched for the literal `WESYS` marker and found:

- 2 models with marker at byte offset 3 (wrapper header starts at byte 0).
- 22 models with marker at byte offset 4099 (candidate wrapper header starts at byte 4096).
- 3 models with marker at byte offset 8195 (candidate wrapper header starts at byte 8192).

For the 25 offset cases, the three bytes immediately before the literal `WESYS` marker align the candidate 16-byte wrapper header so that bytes +4..+7 are `ESYS`, matching the WESYS header signature used by the two offset-zero examples. The updated classifier confirms candidate wrapper-header offsets of 4096 (22 files) and 8192 (3 files), alongside four wrapper headers at offset 0 (two complete and two incomplete).

All 29 first-16-byte prefixes are unique. The 25 offset cases therefore should not be described as a single confirmed alternate format based on prefix equality.

## Candidate WESYS header arithmetic

At candidate wrapper starts 4096 or 8192, the declared compressed-size field equals the full extracted file length minus 16 bytes, not the bytes remaining after the candidate wrapper header.

Consequently, the declared compressed size exceeds the actual bytes after the candidate header by exactly the preceding prefix length:

- candidate start 4096 → declared size exceeds candidate payload by 4096 bytes;
- candidate start 8192 → declared size exceeds candidate payload by 8192 bytes.

The confirmatory wrapper report found that the declared compressed-size field equals file length minus 16 for all 29 files. It equals the actual bytes after the candidate wrapper header only for the four files whose candidate wrapper begins at offset 0. For the 25 offset cases, the declared size exceeds the actual candidate zlib payload by exactly the 4096- or 8192-byte preceding prefix.

This is a reproducible arithmetic observation, not proof that the prefix is padding, encryption, or part of the compressed stream.

## Bounded decompression probe

Using only the bytes after the aligned candidate header as a zlib input:

- 23 of the 25 offset cases yield a partial decoded buffer beginning with `MODEL\0\0\0`, but the zlib stream does not reach EOF and the decoded length is shorter than the declared output length.
- 2 cases fail zlib decoding with invalid block/code-length errors.
- Across all 29, the confirmatory report classifies 2 as complete WESYS/MODEL candidates, 25 as incomplete MODEL streams (including the two offset-zero incomplete streams and 23 partial offset cases), and 2 as zlib errors.
- No partial result is accepted as a complete model and none is passed to the full MODEL parser.

The 2 offset-zero WESYS models previously identified as incomplete also remain incomplete under strict size/EOF checks. The other 2 offset-zero models remain valid under the existing strict decoder and MODEL v19 parser.

## Nested CPK entry metadata cross-check

The same workflow's CPK probe records the companion nested CPK TOC entry for each of the 29 face models. For all 29 entries:

- `is_compressed=false`;
- `file_size=extract_size`;
- the extracted file byte count equals that declared size.

This means the nested CPK entry is not marked as CRI-compressed in the TOC, and the reader reports an equal stored/extracted length. It does not explain the internal 4 KiB/8 KiB prefix or prove whether a separate per-file envelope exists. The CPK `ContentOffset` is archive-level metadata and must not be conflated with the per-file prefix observed inside the extracted MODEL bytes.

## Raw nested CPK byte-range cross-check

The workflow was extended to retain the 29 raw nested CPK blocks containing the sampled face models. A direct read-only comparison was performed against the extracted model bytes using the CPK entry metadata captured by the same probe.

For all 29 model entries:

- TOC reports `is_compressed=false`;
- `file_size=extract_size`;
- the byte range beginning at `file_offset` from the start of the nested CPK matches the extracted model byte-for-byte and by SHA-256;
- the alternative range `ContentOffset + file_offset` does not match.

Therefore, for this sample and this CPK reader's entry metadata, `file_offset` is the matching absolute range from the nested CPK start. Do not add the archive `ContentOffset` to this field. The 4 KiB/8 KiB prefix is present in the actual stored MODEL entry; it is not introduced by the extraction output path or by an accidental offset added during extraction.

This confirms byte provenance and narrows the unresolved issue to the model file's own internal framing/stream boundary. It still does not identify the purpose of the prefix or provide a valid decoder for the incomplete streams.

The automated version of this comparison is wired into `tools/pes_model/dt_cpk_model_entry_byte_audit.py`. It completed in workflow run:
https://github.com/keeyx666/Native-Project/actions/runs/50558563129

The report confirms `exact_source_bytes_confirmed=29`, `source_range_mismatch=0`, and no other statuses. For every one of the 29 entries, the raw byte range at `file_offset` matches the extracted model exactly; adding `ContentOffset` does not match. The workflow retained the raw nested CPK source blocks in artifact `keeyx-face-cpk-probe`, ID `17337908676`.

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

## Regression tests

Added `tools/pes_model/tests/test_dt_cpk_face_model_wrapper_inventory.py` and wired it into the Face CPK Extraction Probe workflow. The four tests cover:

1. WESYS wrapper at byte offset 0;
2. wrapper after a 4096-byte prefix;
3. wrapper after an 8192-byte prefix;
4. truncated zlib stream rejection.

The test step and the full Face CPK Extraction Probe completed successfully in workflow run:
https://github.com/keeyx666/Native-Project/actions/runs/50558458108

This verifies the classifier's boundary arithmetic and incomplete-stream handling on synthetic fixtures. It does not turn any incomplete source model into a valid model.

## Integrity

No original asset modified. No guessed decoder or brute-force transform used. No Body Global reference. No GLB exported. Runtime and Android integration unchanged.
