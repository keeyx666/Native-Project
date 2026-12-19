# PHASE268 — DT CPK WESYS DDS Texture Validation

## Scope and source

Read-only validation of two named texture entries from the original `dt32_x36.cpk` release asset. Body Global is excluded. The CPK SHA-256 is `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`. Both entries were read using the PES effective content base `0x800 + FileOffset`, then decoded from the 16-byte WESYS wrapper using zlib. No source asset or runtime code was modified.

## Results

### Character D normal map

TOC path: `common/character1/model/character/d/low_normal.dds`

- TOC FileOffset: 3,508,224; absolute CPK offset: 3,510,272.
- Stored WESYS payload: 134,313 bytes; stored SHA-256: `4755e385d97e387c00dea3751cf21e22d694c6369697fe3d373b055f3065152b`.
- WESYS zlib decode succeeded.
- Decoded DDS: 174,928 bytes; SHA-256: `d88054b999ba388c9b152528c4fa3463afffb59e8934bc21be193d07f7118c21`.
- DDS header: 256 × 512, DXT5, 10 mip levels, standard 124-byte DDS header; structural validation passed.

This confirms the sibling texture path referenced by both `modD_phone` and `modDc_phone` NormalMap samplers in shared `modD.mtl` is a structurally valid DDS after WESYS decoding. This phase does not visually inspect or semantically classify the normal-map channel convention.

### Shared face hair roughness texture

TOC path: `common/character1/model/character/face/common/hair_parts_roughness.dds`

- TOC FileOffset: 4,046,848; absolute CPK offset: 4,048,896.
- Stored WESYS payload: 77 bytes; stored SHA-256: `efd1828b50fa5705be2c8d3c89154aaac812e6880331e3f1c25790f20cd93787`.
- WESYS zlib decode succeeded.
- Decoded DDS: 152 bytes; SHA-256: `1ccdcf357b19474c4a46541797de972b89d290bf435be527c741d0f5f33b2d34`.
- DDS header: 4 × 4, DXT1, 3 mip levels, standard 124-byte DDS header; structural validation passed.

The 77-byte TOC payload is therefore not a truncated raw DDS. It is a compact WESYS-compressed texture which decodes to a structurally valid 4 × 4 DXT1 DDS. Its name/path does not by itself establish that `hair_d.mtl` consumes it: that MTL has no sampler declaration. The actual consumer/binding remains unresolved.

## Interpretation

1. The WESYS wrapper must be decoded before judging DDS signatures or sizes.
2. The character-D `low_normal.dds` dependency is confirmed at both MTL path level and DDS structure level.
3. The face shared `hair_parts_roughness.dds` is a valid tiny DDS after decoding, but no direct binding to `hair_d.mtl` has been established.
4. Neither result establishes renderer shader semantics, color-space interpretation, channel packing, or a material alias from per-player hair MODEL pointers to another MTL definition.

## Artifact and workflow

- Extraction/validation workflow Run #7: https://github.com/keeyx666/Native-Project/actions/runs/50555846355
- Artifact: `dt-cpk-shared-hair-materials`, includes both decoded DDS files and `named-dds/manifest.json`.
- Decoder/probe source: `tools/pes_model/cpk_probe_named_dds.py`.

## Integrity

- Read-only source inspection; original CPK entries remain unchanged.
- Body Global was not used as a reference.
- This phase validates only the two named DDS entries, not every texture in DT CPK.
