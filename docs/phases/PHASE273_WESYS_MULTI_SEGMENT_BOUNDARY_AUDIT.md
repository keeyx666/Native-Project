# PHASE273 — WESYS Multi-Segment Boundary Audit

## Scope

A read-only scan of every extracted file in the 29 nested player CPK packages, not only MODEL files. The purpose is to distinguish independently framed WESYS segments from one continuous compressed stream.

Source artifact:
- Workflow: https://github.com/keeyx666/Native-Project/actions/runs/50559167691
- Artifact: `keeyx-face-cpk-probe`, ID `17338765958`
- The artifact includes raw nested CPK source blocks and the extracted package assets.

## Inventory observations

Across the extracted package assets:

- 374 files contain at least one aligned WESYS header.
- 380 aligned WESYS header occurrences were found.
- 6 files contain two aligned WESYS headers; all other scanned files contain one.
- All candidate headers were accepted only when the three-byte preamble and `ESYS` bytes aligned with the WESYS marker. No arbitrary byte offset was treated as a header.

The six two-header files are:
- five `hair_col.dds` files, with header offsets 2048 and 4096;
- one `oral_x360.model` file, with header offsets 4096 and 8192.

## Confirmed independent first segments

For each of the five two-header `hair_col.dds` files:
- the first header starts at byte 2048;
- its declared compressed length is 424 bytes;
- exactly those 424 bytes decompress to 3,151 bytes;
- zlib reaches EOF;
- decoded bytes begin with XML `<materialset>`.

For the two-header `oral_x360.model`:
- the first header starts at byte 4096;
- its declared compressed length is 4,077 bytes;
- exactly those bytes decompress to 11,088 bytes;
- zlib reaches EOF;
- decoded bytes begin with DDS magic.

These are complete, independently bounded segments. They must not be merged with the later WESYS payload.

## Later primary segments in the same files

The second header in each of the six files declares a compressed size equal to the whole file length minus 16 bytes, not the bytes remaining after that second header.

When decompressed only from the bytes after the second header to the file boundary:
- the five `hair_col.dds` payloads begin with DDS magic but do not reach zlib EOF or their declared decoded length;
- the second `oral_x360.model` payload begins with MODEL magic but does not reach zlib EOF or its declared decoded length.

The current evidence therefore distinguishes complete embedded metadata/data segments from incomplete later payload streams. It does not establish why the later streams are incomplete.

## Full-package inventory result

The updated segment scanner completed successfully in workflow run:
https://github.com/keeyx666/Native-Project/actions/runs/50559468262

The generated report confirms:
- 374 extracted files contain aligned WESYS headers;
- 380 aligned WESYS segments were found;
- 6 files contain two WESYS headers; the remaining 368 contain one;
- 191 segments pass strict zlib EOF and exact decoded-length validation;
- 170 segments produce recognizable XML/DDS/MODEL prefixes but remain incomplete;
- 19 segments fail zlib decoding;
- 374 headers use a compressed-size field equal to whole-file length minus 16;
- 6 headers use an independently bounded local segment length.

The six multi-header files are all in player folders:
- `1631`: `hair_col.dds` and `oral_x360.model`;
- `2120`, `4502`, `63614`, and `926`: `hair_col.dds`.

For the five `hair_col.dds` files, the first segment at offset 2048 is identical in decoded size and content type: 424 compressed bytes → 3,151 XML bytes beginning with `<materialset>`. For `oral_x360.model` in player folder `1631`, the first segment at offset 4096 is 4,077 compressed bytes → 11,088 DDS bytes. Each first segment reaches zlib EOF and exactly matches its declared decoded length.

The later segments are separate: the five `hair_col.dds` main DDS payloads and the `oral_x360.model` MODEL payload remain incomplete at the extracted file boundary. This report supports the independent-segment interpretation and confirms the scanner did not merge the first metadata/data segment into the later payload.

Artifact: `keeyx-face-cpk-probe`, ID `17338039108`.

## Why this changes the audit method

Earlier model-only inspection classified a file from its first WESYS marker. That is insufficient for files containing multiple wrappers. The new segment inventory:
1. finds every aligned WESYS marker;
2. records each header and declared size;
3. bounds an earlier segment at its declared local compressed length when it fits before the next WESYS header;
4. treats later headers whose size field matches whole-file length minus 16 as a separate whole-file size basis;
5. reports strict zlib EOF and decoded-length checks for each segment independently.

No segment is accepted solely because its decoded prefix resembles XML, DDS, or MODEL.

## New automation

Added:
- `tools/pes_model/dt_cpk_wesys_segment_inventory.py`
- `tools/pes_model/tests/test_dt_cpk_wesys_segment_inventory.py`

The Face CPK Extraction Probe workflow now runs four synthetic regression cases: offset-zero WESYS, prefixed WESYS, two independent WESYS segments, and truncated-stream rejection. It also emits `dt-cpk-wesys-segment-inventory.json`.

The workflow completed successfully:
https://github.com/keeyx666/Native-Project/actions/runs/50559468262

Both WESYS segment regression tests and the full extraction/inventory pipeline passed. Artifact: `keeyx-face-cpk-probe`, ID `17338039108`. The machine-readable report `dt-cpk-wesys-segment-inventory.json` records all 374 files and 380 segment observations.

## Integrity

All operations are read-only. Original CPK, MODEL, DDS, MTL, and XML assets are unchanged. No guessed decoder, brute-force transformation, or prefix stripping was used. No Body Global reference. No GLB exported.
