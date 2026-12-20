# PHASE294 — DT CPK FACE v19 Mesh Material-Slot and MTL Crosswalk

## Scope

FACE-only, read-only audit of the model's material-slot references and their relationship to the descriptor/48-byte candidate region from PHASE291–293. This phase uses the PHASE286 probe's parsed provenance report for the two complete model streams. No Body Global data, source asset changes, parser changes, or GLB export.

## Complete model samples

| Sample | Player | Model SHA-256 | Decoded length |
|---|---:|---|---:|
| CPK 068 | 3214 | `5bbc7aaff076ae515dc085ae2e0cac837860a569709171c2f73b03647758e677` | 188,848 |
| CPK 094 | 881 | `b5c2ea8ce6a703d79b149a654977a62085ab8051932e6462840237227a03dcb9` | 188,848 |

Both model streams were previously strictly decoded and reached zlib EOF. The MTL provenance report records the same MTL SHA-256 for both packages: `6cb3ef5175e335219b657902b3607ffe975fab0debd434c361adada635dd91c6`.

## Mesh-to-material slot crosswalk

The parsed section-6 material-slot references resolve consistently in both samples:

| Mesh index | Section-6 slot | Material pointer target | Material name |
|---:|---:|---:|---|
| 0 | 0 | 188668 (0x2E15C) | `face_phong` |
| 1 | 1 | 188672 (0x2E160) | `eyelash_mat` |
| 2 | 2 | 188676 (0x2E164) | `eyeocclusion_lambert` |
| 3 | 3 | 188680 (0x2E168) | `head_phong` |

The relative material reference values differ by sample (3214: 1128, 1132, 1136, 1140; 881: 1144, 1148, 1152, 1156), while the resolved material pointer targets, slot indices, and material names are identical. This is a useful cross-sample invariant: the per-mesh slot mapping is stable even though the relative reference values are not.

## MTL shader and texture declaration crosswalk

The package MTL provenance reports these exact definitions:

| Material | Shader | Declared samplers |
|---|---|---|
| `face_phong` | `Wrinkle_Face` | DiffuseMap `./face.dds`; NormalMap `./face_normal.dds`; SpecularMap `./face_specular_roughness.dds` |
| `eyelash_mat` | `Constant` | DiffuseMap `model/character/face/common/face_eyelash.dds` |
| `eyeocclusion_lambert` | `Overlay` | DiffuseMap `./eye_occlusion.dds` |
| `head_phong` | `Wrinkle` | DiffuseMap `./face.dds`; NormalMap `./face_normal.dds`; SpecularMap `./face_specular_roughness.dds` |

These are MTL declarations, not proof that the referenced DDS bytes were present in this probe extraction or that a particular mesh uses a particular UV set. The audit does not claim texture files were independently decoded here.

## Relationship to the 0x7F0–0x9E0 region

The material-slot pointer targets lie near the end of the 188,848-byte decoded payload (0x2E1B0). The six repeated 48-byte candidate windows documented in PHASE292–293 lie at 0x8C0–0x9E0. No direct pointer or proven section-range link has been established between those six windows and the four material-slot records.

Consequently:
- material-slot identity and MTL declarations are cross-referenced;
- mesh-to-material assignment is supported by the parsed section-6 provenance;
- the six 48-byte windows remain semantically unclassified;
- no mapping from those windows to a mesh, material, vertex stream, or UV stream is asserted.

## Validation status

| Check | Result |
|---|---|
| Two complete model samples | Available |
| Four material slots per sample | Confirmed by provenance report |
| Slot order and names cross-sample | Match |
| Resolved material pointer targets cross-sample | Match |
| MTL SHA-256 cross-sample | Match |
| MTL shader/sampler declarations | Recorded |
| DDS payload decode in this audit | Not performed |
| 0x8C0–0x9E0 to mesh/material association | Not established |
| Geometry schema / vertex stride / topology | Not established |

## Decision

PHASE294 closes the material-slot-to-MTL declaration crosswalk for the two complete FACE samples. It does not close the geometry interpretation gap. The next phase should inspect the exact section-6 record grammar and verify pointer arithmetic independently, while keeping the 0x7F0–0x9E0 region unlabelled until an explicit structural link is demonstrated.

Original CPK/model assets unchanged. CI not run (documentation-only audit). GLB export remains **BLOCKED**. PR #3 untouched and unmerged.
