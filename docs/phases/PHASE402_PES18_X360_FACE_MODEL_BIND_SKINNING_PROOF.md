# PHASE402 — PES18 X360 FACE MODEL Bind-Matrix and Weighted Rest-Pose Proof

Date: 25 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Claude`  
Checkpoint: `82757c91e36a3d239e0cccd6a18eeb0c1adddeb5`

## Outcome

**PASS:** FACE MODEL v19 Section-0 matrix layout and inverse-reference convention cross-checked against seven same-source body.skl anchors. **PASS:** original 100117 FACE mesh streams pass a weighted bind-pose consistency check across all 2,178 vertices. **OPEN:** DT13 X360 ASK pointer-span rotation/bind encoding and animation-driven facial deformation remain unproven.

This phase separates the matrix convention now supported by source evidence from the opaque transform data in the two ASK files. It does not authorize a GLB/APK or production asset.

## Pinned source identity

| Source | Bytes | SHA-256 |
|---|---:|---|
| DT36 source CPK | 1,720,875,070 | `182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347` |
| `100117/face_high_x360.model` WESYS wrapper | 131,446 | `c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29` |
| Decoded FACE MODEL v19 | 188,720 | `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7` |
| DT32 source CPK | 267,567,962 | `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b` |
| Original `body.skl` wrapper | 3,246 | `114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e` |
| Decoded `body.skl` | 5,240 | `e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a` |
| `face_anim_skel.ask` | 1,827 | `742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad` |
| `face_render_skel.ask` | 1,827 | `81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1` |
| DT13 source CPK | 25,397,832 | `83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766` |

The dedicated workflow downloads DT32, DT36 and DT13 from Release `leeyx-body-v11`, verifies pinned sizes and hashes, and extracts only the required data. Both ASK inputs are re-extracted from the original DT13 CPK during the workflow, not reconstructed from CSV.

## FACE MODEL transform representation

The PES MODEL v19 reader finds 38 named bones and 38 Section-0 type-7 records. Each type-7 record contains twelve big-endian IEEE-754 binary32 values interpreted as a row-major 3×4 affine matrix.

The inverse of each Section-0 matrix is treated as the candidate reference/bind global transform. It was compared with the inverse of the corresponding raw matrix in the original `body.skl` for all seven exact shared anchors:

- `sk_chest`, `sk_neck`, `sk_head`
- `dsk_clavicle_l`, `dsk_clavicle_r`, `dsk_neckback`, `dsk_scm`

Result: **7/7 within 1e-4**, maximum absolute element error `2.2637000973589438e-05`. This is independent same-source support for the Section-0 inverse-reference convention on shared body anchors. It does not prove every facial animation transform or runtime parent semantics.

## Original mesh and weighted bind-pose check

| Metric | Result |
|---|---:|
| Bone palette | 38 |
| Geometry / mesh records | 4 / 4 |
| Original vertices | 2,178 |
| Local mesh palette sizes | 33, 9, 9, 8 |

For every geometry, the audit validates source positions, four floating-point weight lanes, four local bone-index lanes, finite/non-negative weights, normalization within `1e-4`, local index bounds and mesh-to-geometry/palette references. It then composes each matrix-derived global reference transform with its Section-0 inverse-reference matrix and evaluates the original per-vertex weighted positions.

Result:
- Maximum matrix identity error: `2.220446049250313e-16`.
- Maximum weighted source-vertex drift: `2.045685883762314e-06` source units.
- Mean weighted source-vertex drift: `4.319638843796147e-08` source units.
- All four original mesh groups and 2,178 vertices evaluated.

**Interpretation boundary:** this is an algebraic rest-pose check because the global reference transforms are obtained by inverting the same Section-0 matrices used as inverse references. The seven body.skl anchors independently support the matrix convention, but this is not an engine-render capture or animation-driven deformation test.

## Both original X360 ASK variants

Both files use the pinned PES2018 Xbox 360 big-endian ASK v2 layout: 0x30-byte header, 31 × 28-byte records, pointer-data end `0x55C`, name table at `0x570`, and 30 bounded pointer spans.

Both ASK files contain the same ordered 31 bone names and parent graph. There are 29 exact name joins to the FACE MODEL palette. ASK-only names remain `skf_head` and `NMdriverB`; `skf_head` to MODEL `sk_head` is a candidate root anchor only, not an alias.

### Inline position cross-check

ASK inline XYZ values were compared with local translations reconstructed from matrix-derived FACE MODEL references, using the ASK parent graph and candidate `skf_head`/`sk_head` root anchor:

| ASK variant | Joins | Mean error | Maximum error |
|---|---:|---:|---:|
| Animation | 29 | 0.0244685963 | 0.1822123591 |
| Render | 29 | 0.0072298521 | 0.0121088562 |

The higher animation-variant errors are dominated by the lower-lip offsets. Render ASK is the closer rest-position match, but this is position-only and does not decode or validate ASK rotation.

Exactly three inline XYZ records differ: `skf_lip_b_l`, `skf_lip_b_r`, and `skf_lip_b_c`, with delta lengths `0.1619833129`, `0.1619833212`, and `0.1789073270` source units. The 30 pointer spans have the same size histogram; one is byte-identical and 29 differ. The spans remain bounded opaque bytes with hashes, not identified as quaternions, matrices or inverse binds.

## Implementation and regression

New evidence-only tools:
- `tools/pes_model/pes18_x360_face_bind_skinning_proof.py`
- `tools/pes_model/tests/test_pes18_x360_face_bind_skinning_proof.py`

The proof script reuses the repository's strict MODEL v19 geometry/skin parser. It rejects altered source hashes, malformed ASK layout, unexpected bone/geometry/mesh/vertex census, invalid weights/local palettes, body-anchor mismatch, changed lower-lip discrepancy and pointer-span regression.

The focused suite contains **10 unit tests** covering affine inverse/composition, singular-matrix rejection, seven-anchor matching/rejection, ASK v2 parsing, and malformed ASK length/parent/pointer/name/finite-value rejection. The full-source workflow step separately executes the model/weight/index and 2,178-vertex rest-pose integration check.

The workflow uploads the JSON proof, audit metadata, and the three small ASK/FRIG source files. It does not upload the large CPK sources and removes its temporary source directory at completion.

## Gates

| Gate | Status |
|---|---|
| Exact 100117 FACE MODEL source identity and v19 structure | PASS |
| Section-0 3×4 big-endian matrix layout | PASS |
| Inverse-reference convention cross-checked against seven body.skl anchors | PASS |
| Original mesh positions, weights and local palette indices structurally valid | PASS |
| Weighted bind-pose rest consistency over all 2,178 vertices | PASS — algebraic check |
| Animation/render lower-lip XYZ discrepancy characterized | PASS |
| ASK pointer-span rotation/bind encoding decoded | OPEN |
| Complete ASK 3D bind transforms and coordinate basis proven | OPEN |
| `skf_head` to `sk_head` render-root binding proven | OPEN — candidate only |
| `NMdriverB` role and binding proven | OPEN |
| GANI quaternion axis/sign, vector scale and timebase proven | OPEN |
| Animation-driven deformation of original 100117 face vertices | NOT VALIDATED |
| Production GLB/APK approval | NO |

## Next proof required

1. Decode the heterogeneous X360 ASK pointer spans from source evidence and validate their semantics across both variants. Do not infer quaternion meaning from span size alone.
2. Independently establish render-root/helper parent semantics and the `skf_head`/`sk_head` connection.
3. Resolve animation/render lower-lip rest discrepancy and the unmatched driver/weighted-bone cases without invented aliases.
4. Apply a source-verified Face GANI clip using a proven quaternion basis, vector convention and timebase to the actual 2,178 weighted vertices. Validate plausible controlled jaw, blink, brow and mouth deformation plus per-mesh/index/weight integrity.

Until those gates pass, the report remains diagnostic only. No production GLB, APK, roster, player registry or save data is created or modified. `main` is not changed.
