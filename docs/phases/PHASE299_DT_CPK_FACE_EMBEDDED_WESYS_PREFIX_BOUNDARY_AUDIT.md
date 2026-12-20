# PHASE299 — DT CPK FACE Embedded WESYS Prefix Boundary and Opaque-Region Audit

## Scope

FACE-only byte inspection of the WESYS boundaries and leading regions recorded in the PHASE286 artifact. This phase checks exact bytes around the wrapper on representative FACE high-model files and uses the aggregate opaque-region inventory. No Body Global work, asset edits, decompression repair, or GLB export.

## Direct byte checks

Two extracted FACE high-model files were re-opened from the probe artifact:

| CPK / player | File size | WESYS header offset | Prefix length | WESYS header |
|---|---:|---:|---:|---|
| CPK 004 / 1080 | 140,345 | 0 | 0 | `01100157455359530002242900030cc0` |
| CPK 005 / 1102 | 131,412 | 4,096 | 4,096 | `0110015745535953000201440002f970` |

The WESYS marker begins three bytes after the 16-byte header start, as expected by the existing wrapper inventory. In both files the zlib stream begins immediately after the 16-byte header and starts with `78 DA`. The decoded stream begins with `MODEL`, but the zlib decoder does not reach EOF and the decoded length is shorter than the declared decoded length.

For CPK 005/player 1102, the 4,096-byte leading region is present in the exact extracted entry. Its SHA-256 is `7ffbc9626b5a4be85b8abcd07bd63e58be0980c080be5d4265294d5d4c0620fa`. The region is high-entropy binary data, not zero padding. It has no recognized signature at its start in the existing signature scan.

## Aggregate prefix characterization

The PHASE286 opaque-region inventory covers 160 files with non-empty leading regions:

- 142 regions of 4,096 bytes;
- 13 regions of 8,192 bytes;
- 5 regions of 2,048 bytes;
- 157 unique region hashes;
- mean Shannon entropy approximately 7.92692 bits/byte;
- mean zero-byte ratio approximately 0.00340;
- no recognized known signature at the prefix start.

For the `face_high_x360.model` family specifically, 25 files have leading regions: 22 of 4,096 bytes and 3 of 8,192 bytes. All 25 prefix hashes are unique. This does not resemble a single shared constant padding block.

## Boundary conclusion

The evidence confirms that the embedded WESYS wrapper begins after a non-empty, high-entropy, file-specific leading region in those 25 entries. It does **not** identify the region as encryption, compression, a second model, or a separate resource. No cryptographic or codec transform has been established.

The declared compressed-size field remains file-size-minus-16 even when the WESYS header starts at 4,096 or 8,192. Thus the declared size includes the leading region in its arithmetic basis, while the actual zlib input after the wrapper is shorter by exactly the prefix length. This is a format inconsistency/variant to investigate, not a reason to shift the CPK extraction boundary.

## Safe next step

Do not strip, decrypt, decompress, prepend, or append the prefix speculatively. The next useful evidence is a documented WESYS/container specification or a known-good decoder that explains the leading region and the size-field convention. In parallel, preserve the 2 complete offset-zero FACE model samples as the only currently proven geometry-format references.

## Outcome

- Wrapper boundaries directly checked on representative offset-zero and 4,096-prefix FACE high-model entries.
- Prefix aggregate statistics re-confirmed from the PHASE286 inventory.
- Prefix semantics: **unknown**.
- No extraction-offset correction or stream repair justified.
- Original assets unchanged; CI not run (documentation-only audit).
- GLB export remains **BLOCKED**.
- PR #3 untouched and unmerged.
