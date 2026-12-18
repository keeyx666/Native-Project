# Phase 146 — FMDL Attribute Preflight

## Result

- 126/126 character-subtree FMDL files parsed.
- 178/178 mesh records passed attribute bounds and numeric validation.
- 0 file-level errors; 0 mesh-level errors.
- 141,310 position samples checked.
- 141,310 normal samples checked.
- 140,451 tangent samples checked.
- 141,310 skin-weight channel samples and 141,310 bone-index channel samples checked for buffer validity.
- 141,310 UV0 samples and 88,561 UV1 samples checked.
- 25,465 color samples checked.

## Attribute encoding IDs used by this preflight

| Attribute type | Meaning | Validated samples |
|---:|---|---:|
| 0 | Position | 141,310 |
| 1 | Bone weights | 141,310 |
| 2 | Normal | 141,310 |
| 3 | Vertex color | 25,465 |
| 7 | Bone indices | 141,310 |
| 8 | UV0 | 141,310 |
| 9 | UV1 | 88,561 |
| 14 | Tangent | 140,451 |

## Scope and limitations

This is a read-only preflight. It validates supported attribute encodings, byte ranges, and finite numeric values. Skin channels are checked for presence and readable byte ranges only; bone indices are not yet resolved against the SKL hierarchy, and weights are not yet normalized or converted to glTF joints/weights. Material references are inventoried by ID but material/texture resolution and FTEX decoding are not performed. This phase does not export GLB, alter the Android renderer, build an APK, or push to GitHub.

## Reproduce

```bash
python tools/pes_model/fmdl_attribute_preflight.py \
  "/path/to/Asset/model/character" \
  --output PHASE146_FMDL_ATTRIBUTE_PREFLIGHT.json
```

Native contract tests: `node --test backend/test/native-release-contract.test.js` — 9/9 passed during this phase.
