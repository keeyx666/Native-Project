# KeeyX Phase 149 — SKL Structure Preflight

## Result

A read-only structural observation pass was run over the supplied model-v11 `.skl` files.

- `.skl` files observed: **7 / 7**
- Files with at least a 16-byte header: **7 / 7**
- Truncated files: **0**
- All seven files expose the same first header field (`12`) and third header field (`56`).
- The second header field correlates with the candidate record span: `candidate_count × 56 + 12` exactly equals the fourth header field in all seven files.
- Printable bone-name-like tokens were found in all seven files; examples include `sk_chest`, `sk_head`, `sk_hand_l`, and `sk_foot_r`.

The arithmetic correlation is a strong structural clue, not a verified record schema. For example, `body.skl` has a candidate count of 175 and a candidate span of 9,812 bytes, but only 137 unique tokens matching the conservative bone-name pattern were observed. The difference is not silently treated as missing bones or resolved by guessing.

## What this phase establishes

The files are not merely header-sized containers: their header values have a consistent arithmetic relationship, and the payload contains readable bone-name-like strings. This is useful evidence for the next parser investigation.

## What this phase does NOT establish

- The exact 56-byte record layout or the meaning of every field.
- Parent indices, hierarchy ordering, or whether the apparent count includes helper/unnamed entries.
- Whether the binary values are matrices, quaternions, translations, scales, or another representation.
- Bind pose / inverse bind matrices or coordinate conventions.
- A verified mapping between these external SKL files and the FMDL mesh bone groups.
- A valid GLB skin, GLB export, renderer integration, or APK build.

The public FMDL Viewer README documents a bundled `pes-skeleton.json` for its animation/body-shape features and a ported FMDL parser; it does not publish a binary specification for these `.skl` files. Therefore this phase deliberately stops before interpreting transform records. See the project's format and asset overview: https://github.com/MFGood/FMDL-Viewer

## Added files

- `tools/pes_model/skl_structure_preflight.py` — repeatable read-only structural observation tool.
- `PHASE149_SKL_STRUCTURE_PREFLIGHT.json` — per-file observations and gate status.

## Gate decision

**GLB conversion is not yet approved.** The next step is to obtain or implement a verified SKL record parser, validate its hierarchy and transform interpretation against a known reference, then bind one representative FMDL mesh and visually inspect the resulting GLB. No model was modified in this phase.
