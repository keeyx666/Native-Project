# KeeyX Phase 150 — SKL / FMDL Name Correspondence Audit

## Result

A read-only exact-name comparison was completed across the supplied model-v11 character assets.

- External `.skl` files scanned: **7 / 7**
- FMDL files parsed for embedded bone names: **126 / 126**
- FMDL parse errors: **0**
- Comparison method: exact string overlap between printable SKL bone-name tokens and the embedded FMDL bone-name table.

## Representative correspondence observations

| FMDL asset | Best SKL name candidate | Exact name overlap |
|---|---|---:|
| `common/arm.fmdl` | `common/body.skl` | 20 / 20 FMDL bone names |
| `common/facial.fmdl` | `common/face.skl` | 33 / 33 FMDL bone names |
| `common/eye.fmdl` | `common/face.skl` | 2 / 2 FMDL bone names |

These results identify strong **name-correspondence candidates** for the tested assets. The audit also shows that the hand-specific SKL files share a smaller set of arm/hand names with `arm.fmdl`, which is consistent with modular asset naming but is not proof of the intended runtime attachment.

## What this phase establishes

1. The external SKL payloads contain readable bone-name tokens that can be compared against FMDL's embedded bone tables.
2. Several representative FMDL assets have complete exact-name coverage in a likely companion SKL file.
3. The Phase 150 report records the best three SKL candidates for every FMDL file, with overlap counts and sample names.

## What this phase does NOT establish

- The external SKL 56-byte candidate record layout is not decoded.
- Exact SKL record order is not matched to FMDL bone indices.
- Parent hierarchy and transform equivalence are not proven.
- Bind pose, inverse bind matrices, coordinate basis, and scale conventions are not validated.
- No GLB skin, mesh, material, or texture export was generated.

**Important:** identical names are evidence for association only. They are not enough to safely generate glTF joint indices or inverse-bind matrices. GLB export remains gated until index order and transforms are verified against a known reference or a validated parser.

## Added / updated files

- `tools/pes_model/skl_fmdl_name_correspondence.py` — repeatable read-only name comparison.
- `tools/pes_model/fmdl_skin_material_preflight.py` — now includes embedded bone names in its report output for downstream audits.
- `PHASE150_SKL_FMDL_NAME_CORRESPONDENCE.json` — full machine-readable comparison report.

## Gate decision

**Name correspondence: PASS for the observed candidates.**  
**External SKL index/transform decoding: NOT VERIFIED.**  
**Single-mesh GLB skin export: NOT APPROVED yet.**

Next: use a documented skeleton reference to verify index order and transform conventions, then implement a small controlled conversion proof.
