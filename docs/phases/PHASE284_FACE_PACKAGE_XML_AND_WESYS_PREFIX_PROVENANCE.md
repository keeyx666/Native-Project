# PHASE284 — FACE Package XML, Nested CPK Entry, and WESYS Prefix Provenance

## Scope

Cross-reference the player-local `face.xml` configuration with local model/material files, the nested CPK TOC entry records, and every non-empty leading region before an aligned WESYS header. This is a provenance and declared-reference audit only; it does not decode opaque prefix bytes or alter assets.

Workflow:
https://github.com/keeyx666/Native-Project/actions/runs/50561703283

Artifact:
- `keeyx-face-cpk-probe`, ID `17339476242`
- `dt-cpk-face-package-xml-prefix-provenance.json`
- `dt-cpk-face-asset-entry-byte-audit.json`

## Confirmed package-to-player structure

The 29 sampled player folders are distributed across 29 nested CPK files. Each sampled nested CPK contains exactly one player folder in this FACE package sample.

All 29 `face.xml` files:
- have a byte-zero WESYS wrapper;
- pass strict zlib EOF and exact decoded-size checks;
- parse as XML;
- resolve every declared local model wildcard to a file in that player's package.

The declarations are:

| Declaration | Count | Local model match |
|---|---:|---:|
| `./face_high_*.model`, type `face_neck` | 29 | 29/29 |
| `./oral_*.model`, type `mouth` | 2 | 2/2 |

The two mouth-model packages are player folders `1631` and `2137`. Their XML references shared material path `model/character/face/common/mouth.mtl`; this is not a player-local material path.

All 29 `face_neck` declarations reference local `./face.mtl`, and all 29 local files are present. This confirms the configuration's declared binding, not successful decoding of every `face.mtl` payload.

The `<dif>` block in `face.xml` was intentionally left uninterpreted.

## WESYS leading-region source provenance

All 160 files with a non-empty leading region before the first aligned WESYS header were cross-checked against their nested CPK TOC entry ranges:

- **160/160** leading regions match the exact source bytes at the TOC `file_offset`.
- **0** leading-region source-range mismatches.
- All 160 corresponding CPK entry offsets are non-zero; these regions are part of the stored entry bytes, not the nested CPK file header.
- The alternative `content_offset + file_offset` basis is not the matching range.
- Prefix sizes: 142 × 4096 bytes, 13 × 8192 bytes, 5 × 2048 bytes.

This establishes where the bytes are stored. It does not establish what the opaque regions mean or how the model/texture streams should be decoded.

## Expanded exact-byte audit

The source-byte audit now includes the two XML-declared `oral_x360.model` files:

| Asset family | Entries | Exact source bytes |
|---|---:|---:|
| All audited FACE model/texture/material families, including oral models | 344 | 344/344 |

Every audited entry matches the raw nested CPK bytes using `file_offset` from the nested CPK start. No entry matched the `content_offset + file_offset` alternative.

## Automation added

Added:
- `tools/pes_model/dt_cpk_face_package_xml_prefix_provenance.py`
- `tools/pes_model/tests/test_dt_cpk_face_package_xml_prefix_provenance.py`

The entry-byte audit now includes `oral_x360.model`. The workflow tests strict XML wrapper decoding, rejects incomplete streams, verifies local wildcard resolution, and distinguishes shared material references from local files.

The Face CPK workflow completed successfully. All audit and regression steps, including the new package XML/prefix provenance cross-reference, passed.

## Gate status

This phase improves source provenance and confirms the package's declared model/material references. It does not resolve the 27 incomplete FACE MODEL streams or make any player's core face texture set ready. GLB export remains blocked.

## Integrity

Read-only analysis. Original CPK entries and extracted assets unchanged. No prefix stripping, decoder guessing, or DIF interpretation. No Body Global reference. No GLB exported.
