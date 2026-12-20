# PHASE298 — DT CPK FACE Source-Entry Fidelity and Embedded WESYS Boundary Audit

## Scope

FACE-only continuation of PHASE297. Rechecked the PHASE286 source-entry byte audit and wrapper inventory for all 29 `face_high_x360.model` assets. Goal: determine whether the incomplete streams can be explained by a bad CPK extraction offset. No Body Global work, source asset edits, parser changes, or GLB export.

## Key result: extraction bytes are exact

All 29 FACE high-model entries have:
- `status = exact_source_bytes_confirmed`;
- extracted size equal to CPK `file_size` and `extract_size`;
- the source byte range at `file_offset_from_cpk_start` matching the extracted file SHA-256;
- no match at the alternative `content_offset + file_offset` basis.

Therefore, the 29 extracted model files are not missing bytes because the CPK entry was sliced from the wrong base. Re-running the same extraction with a different CPK content-offset adjustment would be incorrect.

## Embedded wrapper boundary distribution

The wrapper inventory records:

| WESYS header start | Number of FACE high-model files |
|---:|---:|
| 0 | 4 |
| 4096 | 22 |
| 8192 | 3 |
| **Total** | **29** |

For the 25 files whose WESYS header begins after byte zero, the leading prefix is part of the exact CPK entry bytes. The wrapper signature is found at byte 3 within the 16-byte header (the WESYS header begins at the listed offset).

The declared compressed-size field is reported as file size minus 16 for all 29 files. For embedded wrappers, the zlib bytes available after the actual wrapper are shorter than that declared value by exactly the leading prefix length:
- 4096-byte prefix → 4096-byte declared/available difference;
- 8192-byte prefix → 8192-byte declared/available difference.

This arithmetic explains the discrepancy in the inventory. It does not prove whether the size field is container-relative, whether the prefix is a separate data region, or whether a further container-level transform is expected.

## Strict decode outcome unchanged

| Classification | Count |
|---|---:|
| Complete WESYS/MODEL stream | 2 |
| Incomplete WESYS/MODEL stream | 25 |
| zlib error | 2 |
| **Total** | **29** |

The two complete samples remain CPK 068/player 3214 and CPK 094/player 881. Both have wrapper offset zero, zlib EOF true, and exact declared/actual decoded-length agreement.

The 25 incomplete streams expose MODEL magic but do not reach zlib EOF. The two zlib-error streams fail decompression. Since the extracted entry bytes are confirmed exact, this audit does not relabel them as extraction truncation.

## Recovery decision

No byte-recovery or padding operation is justified by the available evidence. In particular:
- do not prepend or append synthetic bytes;
- do not feed the leading prefix into zlib as an assumed correction;
- do not subtract the prefix from the wrapper's declared size and treat the stream as complete;
- do not substitute `hair_high_x360.model` or `hair_d_x360.model` as FACE geometry samples; they are distinct asset families.

The remaining question is the format-level meaning of the embedded prefix and size convention, or whether the original source entries themselves contain incomplete/variant streams. Resolving that requires an independent original CPK or a documented WESYS/container specification, not a changed extraction offset.

## Outcome

- Exact CPK source-byte fidelity: confirmed for all 29 FACE high-model entries.
- Incorrect extraction-base hypothesis: rejected for this dataset.
- Wrapper/prefix size discrepancy: measured and correlated with prefix length.
- Additional complete FACE high-model sample: none recovered.
- PHASE296 section-6 rule remains validated on two complete samples only.
- Original assets unchanged; CI not run (documentation-only audit).
- GLB export remains **BLOCKED**.
- PR #3 untouched and unmerged.
