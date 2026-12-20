# PHASE282 — Rejected Prefix-Concatenation Hypothesis for FACE MODEL WESYS Streams

## Question

For FACE MODEL files whose aligned WESYS header begins at byte 4096 or 8192, the header's declared compressed size equals the whole file length minus 16 bytes. The bytes available after the header are shorter by exactly the leading-region length.

A narrowly defined hypothesis was tested: perhaps the leading bytes and the bytes after the WESYS header form one zlib stream when concatenated in their original file order, with the 16-byte WESYS header excluded.

## Test

For each of the 25 FACE MODEL files whose aligned WESYS header begins at byte 4096 or 8192, the candidate input was constructed in memory as:

`raw_file[0:header_offset] + raw_file[header_offset+16:end]`

No bytes were written back and no original asset was modified.

This candidate's length equals the WESYS declared compressed-size field exactly for all 25 files.

## Result

- 25/25 concatenated candidates fail zlib decoding with `incorrect header check`.
- The original post-header payload alone still yields 23 partial MODEL outputs and 2 zlib errors.
- The four offset-zero cases are unchanged by the concatenation operation: two complete MODEL streams and two incomplete MODEL streams.
- No additional valid MODEL was recovered.

## Interpretation

The exact size arithmetic does not mean the leading region can simply be prepended to the post-header payload. That specific reconstruction hypothesis is rejected by the zlib header check across all 25 offset cases.

This does not identify the leading-region format or exclude other documented framing rules. It only rules out this one direct concatenation as a valid zlib input.

## Related confirmed gates

- Raw nested CPK source-byte provenance: 29/29 FACE MODEL entries match extracted bytes exactly.
- Partial MODEL material-section probe: 2/29 material tables available; the other 27 section-4 and section-6 headers are beyond the partial decoded buffer.
- No partial-stream mesh/material mapping recovered.
- GLB export remains blocked.

## Integrity

Read-only in-memory test. No prefix stripping, byte reordering, padding, synthesis, or decoder guessing beyond the single explicitly stated candidate. Original assets unchanged. No Body Global reference. No GLB exported.
