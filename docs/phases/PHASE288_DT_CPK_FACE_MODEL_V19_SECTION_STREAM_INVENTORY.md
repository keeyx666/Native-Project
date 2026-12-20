# PHASE288 — DT CPK FACE Model v19 Section/Stream Inventory

## Scope

Read-only inventory of the two strictly decoded FACE model v19 samples (3214 / CPK 068 and 881 / CPK 094) available in the PHASE286 probe artifact. This phase inventories bounded stream and header/TOC facts to prepare the next DIF-to-model comparison. It does not infer geometry semantics from offsets or values.

Body Global is explicitly out of scope. No original CPK, XML, DIF, MODEL, MTL, or DDS asset is modified. No GLB is exported.

## Input provenance

- GitHub Actions artifact: `keeyx-face-cpk-probe`
- Artifact ID: `17340265341`
- Workflow run: `50562796514`
- Archive: `keeyx-face-cpk-probe-phase286.zip`

## Model wrapper / stream gate

| Field | 3214 / CPK 068 | 881 / CPK 094 |
|---|---:|---:|
| Source path | `.../3214/face_high_x360.model` | `.../881/face_high_x360.model` |
| File bytes | 129,510 | 132,173 |
| Compressed payload bytes | 129,494 | 132,157 |
| Declared decoded bytes | 188,848 | 188,848 |
| Actual decoded bytes | 188,848 | 188,848 |
| zlib EOF | true | true |
| Decoded magic | `MODEL` | `MODEL` |
| Model version | 19 | 19 |
| Decoded SHA-256 | `7b15af4c06c7a4dd0bfe10a71adac5763978edc4f72a83a2a4a12b3f4e07e2a1` | `7fda26bc86b63a8c88f515e7b2c56b35068582429eb8d8a3845bc3b76f427f79` |

Both streams satisfy wrapper declared-size, actual-size, zlib EOF, and decoded MODEL magic checks. The two decoded payloads are equal length but differ at 106,513 byte positions. Treat them as separate player-specific model payloads.

## Header and directory observations

The common leading structure is byte-identical across the two decoded samples through offset `0x27` (40 bytes). The observed big-endian words include:

| Offset | Observed value | Treatment |
|---|---:|---|
| `0x00` | `MODEL\0\0\0` | Magic |
| `0x08` | `0x00000010` | Raw header word |
| `0x0C` | `0x00000013` | Version 19 |
| `0x10` | `0x20000000` | Raw header word |
| `0x14` | `0x00000000` | Raw header word |
| `0x18` | `0x0000000C` | Raw header word |
| `0x1C` | `0x0000000B` | Raw header word |
| `0x20` | `0x00000004` | Count-like value; not semantically named |
| `0x24` | `0x00000038` | Directory-like value; not semantically named |

The following big-endian words at `0x28–0x4C` are recorded as raw directory candidates, not yet as proven section offsets:

`0x28=0x00000ADC`, `0x2C=0x0002DB28`, `0x30=0x0002DBC8`, `0x34=0x0002DC7C`, `0x38=0x0002DE08`, `0x3C=0x0002E0D8`, `0x40=0x0002E154`, `0x44=0x0002E12C`, `0x48=0x0002E138`, `0x4C=0x0002E144`.

Values from `0x2C` onward vary between the player models, so they must be resolved using the model's own directory/section grammar. They are not safe to treat as a monotonic offset table without additional structural proof.

## Recovered material/mesh relationship

The existing bounded material probe successfully recovers four section-4 entries and four section-6 entries in each sample:

| Mesh index | Section-6 slot | Material name |
|---:|---:|---|
| 0 | 0 | `face_phong` |
| 1 | 1 | `eyelash_mat` |
| 2 | 2 | `eyeocclusion_lambert` |
| 3 | 3 | `head_phong` |

The same four material names and four-slot mesh association are observed in both samples. This is a material association only; it does not establish the byte layout of vertex, index, normal, UV, or other geometry streams.

## Coverage limits

The PHASE286 inventory covers 29 FACE model files. Its wrapper classification is:

- 2 strict complete streams;
- 25 recognized partial streams;
- 2 zlib-error candidates.

The two strict complete streams are the 3214 and 881 samples above. The other 27 files cannot be used as fully decoded model controls yet. Partial decompression output is not treated as a valid complete model and no parser recovery is inferred.

## PHASE288 result

- Wrapper/decoded stream boundaries: **PASS** for 2/2 selected complete samples.
- MODEL magic/version and decoded-length checks: **PASS** for 2/2.
- Material/mesh slot inventory: **PASS** for 2/2.
- Full geometry section byte-range/stride/count inventory: **NOT YET PROVEN**.
- DIF triplet semantic mapping: **NOT PROVEN**.
- Original asset integrity: **read-only; unchanged**.
- GLB export: **BLOCKED**.
- Branch: `main`; PR #3 remains unmerged.

## Next gate

Continue with a bounded parser for the v19 section directory and geometry-bearing records. Each candidate section must have validated start/end bounds, count/stride arithmetic, and cross-sample consistency before it can be labelled. Then compare candidate data to DIF slots using exact/derived transforms with negative controls. Numerical proximity alone is insufficient.
