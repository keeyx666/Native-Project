# PHASE274 — Per-Player FACE Material Definition Coverage

## Scope

Determine whether the per-player FACE material definitions can be recovered consistently across the 29 nested CPK packages, including the five packages whose `face.mtl` files are not directly WESYS-decodable.

This phase addresses material-definition availability only. It does not claim that every model's runtime material pointer table has been parsed.

## Sample and source

- 29 per-player nested CPK packages from Face CPK Extraction Probe artifact `17338039108`.
- Raw nested CPK bytes and extracted files are retained in that artifact.
- Full WESYS segment inventory: 374 files, 380 WESYS segments, 6 multi-header files.

## 24 directly decodable face.mtl files

Twenty-four player packages contain `face.mtl` with a WESYS header at byte 0. All 24:
- pass zlib EOF and exact decoded-length checks;
- decode to 3,151 bytes of XML `materialset`;
- have the same decoded SHA-256:

`68aac8ef89bb66b248e3c7cd33128af3bde9e3dbd5c23a059b0d9f84ac65966f`

## Five packages with opaque face.mtl bytes

Player folders `1631`, `2120`, `4502`, `63614`, and `926` each contain a 440-byte `face.mtl` file whose first bytes do not contain an aligned WESYS header and which does not parse as the same direct WESYS/XML representation. The five raw files have distinct SHA-256 values. Their encoding is unresolved; they are not labelled encrypted or assigned a guessed decoder.

Each of these five packages also has a `hair_col.dds` file containing two aligned WESYS headers:
- first header at offset 2048;
- declared compressed segment length 424 bytes;
- decoded output length 3,151 bytes;
- strict zlib EOF and exact length match;
- decoded output begins with `<materialset>`.

The decoded XML from all five embedded segments has the exact same SHA-256 as the 24 directly decoded `face.mtl` outputs:

`68aac8ef89bb66b248e3c7cd33128af3bde9e3dbd5c23a059b0d9f84ac65966f`

Thus, the same FACE material-definition XML content is recoverable for all 29 sampled player packages through one of two observed storage locations:
- 24 packages: directly from `face.mtl`;
- 5 packages: from the first independently bounded WESYS segment embedded in `hair_col.dds`.

This is a content-equivalence finding. It does not prove which file the runtime loader selects in those five packages.

## Recovered material definitions

The shared XML defines four material entries:

| Material | Shader | Key texture references |
|---|---|---|
| `face_phong` | `Wrinkle_Face` | `./face.dds`, `./face_normal.dds`, `./face_specular_roughness.dds` |
| `head_phong` | `Wrinkle` | `./face.dds`, `./face_normal.dds`, `./face_specular_roughness.dds` |
| `eyelash_mat` | `Constant` | `model/character/face/common/face_eyelash.dds` |
| `eyeocclusion_lambert` | `Overlay` | `./eye_occlusion.dds` |

The previously parsed MODEL v19 samples in player folders `3214` and `881` have four mesh-to-material associations that resolve to these same four definitions. For the remaining 27 models, the package-level material definitions are now recoverable, but their own MODEL pointer tables are still not fully parsed. Do not propagate the two-model mesh-index mapping to the remaining 27 as a verified fact.

## Relationship to the embedded hair_col payload

The first WESYS segment in those five `hair_col.dds` files decodes to materialset XML, while the later WESYS segment decodes to a partial DDS payload. This is another confirmed example of multiple independent payloads inside one extracted asset. The later DDS payload remains incomplete and is not repaired or synthesized.

## Status and next gates

- FACE material-definition content: recovered and hash-equivalent across 29/29 packages.
- Runtime file-selection rule: unresolved for the five opaque `face.mtl` cases.
- MODEL mesh pointer tables: fully validated for 2/29; 27 remain blocked by incomplete or invalid MODEL streams.
- Texture DDS payloads: individual completeness and dimensions still require their own strict validation.
- GLB export: blocked until each target model's geometry, UVs, skinning, hierarchy, transforms, material pointers, and textures are validated.

## Integrity

Original assets unchanged. No Body Global reference. No guessed decoder or brute-force transform. No GLB exported.
