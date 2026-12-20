# PHASE277 — Opaque WESYS Leading Regions and Inter-Segment Gap Inventory

## Scope

Hash and compare bytes before the first aligned WESYS header and between adjacent WESYS segments across the 29-player extracted package sample. This is a boundary and byte-identity inventory only. No leading region is labelled as padding, metadata, encryption, or compressed content.

Source artifact:
- Face CPK Extraction Probe: https://github.com/keeyx666/Native-Project/actions/runs/50559468262
- Artifact: `keeyx-face-cpk-probe`, ID `17338039108`

## Leading regions

Across 374 files containing aligned WESYS headers:
- 160 have a non-empty leading region before their first aligned WESYS header;
- 142 leading regions are 4096 bytes;
- 13 are 8192 bytes;
- 5 are 2048 bytes;
- none of the 160 leading regions is all zero;
- 157 distinct (length, SHA-256) pairs were observed.

There are only three exact duplicate groups, each containing two `hair_d_x360.model` files with a 4096-byte leading region:
- player folders `63614` and `928`;
- player folders `866` and `892`;
- player folders `920` and `934`.

All 108 DDS files with a non-zero first-header offset have unique leading-region hashes; none is all-zero. Therefore the DDS leading regions cannot be treated as a common zero-filled alignment pad or as one repeated shared byte block.

## Inter-segment gaps

The six files containing two WESYS headers have six non-overlapping gaps between the first segment's declared payload end and the next header:

- Five `hair_col.dds` files each have a 1608-byte gap. All five gaps are byte-identical, with SHA-256:
  `93fc251bf6933bf3407320cf669587a93635affebf3f535119bc7e3b3213a180`
- One `oral_x360.model` file has a 3-byte gap. Its bytes are `1a 0c 46`.

The five repeated 1608-byte gaps contain 1601 non-zero bytes. They are not zero padding. Their meaning remains unresolved.

## Interpretation

The leading regions are generally file-specific byte sequences, while a small number of hair_d packages share exact leading-region blocks and five hair_col packages share an exact inter-segment gap. This shows that byte regions around WESYS boundaries are structured/reused in some places, but it does not establish their role.

Do not strip or discard these regions. Do not concatenate them into zlib payloads. Do not assume the repeated hair_col gap is ignorable padding. The strict decoder must continue to operate only on independently bounded WESYS segments.

## Automation added

Added:
- `tools/pes_model/dt_cpk_wesys_region_inventory.py`
- `tools/pes_model/tests/test_dt_cpk_wesys_region_inventory.py`

The Face CPK Extraction Probe workflow now tests leading-region hashing, inter-segment gap hashing, zero-length prefixes, and files without WESYS headers. It emits `dt-cpk-wesys-region-inventory.json`.

The inventory completed successfully in:
https://github.com/keeyx666/Native-Project/actions/runs/50560236150

The generated `dt-cpk-wesys-region-inventory.json` confirms all counts above: 374 files, 160 non-empty leading regions, 157 unique hashes, and six inter-segment gaps with the same repeated-group hashes. The four synthetic region-inventory regression tests also passed.

## Integrity

Read-only byte hashing only. Original CPK and extracted files unchanged. No inferred decoder, prefix stripping, gap removal, or asset repair. No Body Global reference. No GLB exported.
