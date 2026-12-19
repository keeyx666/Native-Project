# KeeyX Phase 179 — Body v11 Per-Mesh Active Influence to SKL Audit

## Scope and method

Ran the updated read-only FMDL skin parser against the complete extracted Body Global Model v11 `Asset` tree. The parser follows each nonzero vertex influence through:

`vertex local slot -> mesh bone group entry -> FMDL embedded bone index -> bone name`.

Decoded all seven supplied SKL files using the validated 12-byte header and 56-byte records. For each FMDL with active weighted influences, compared the set of active bone names against SKL name sets. A candidate means that the SKL contains every active name; it is not proof of the intended companion skeleton.

The package manifest `common_package.fpk.xml` was also inspected for package membership and directory context.

## FMDL parse and mesh results

- FMDL files discovered: **127**
- FMDL files parsed: **127/127**
- File parse failures: **0**
- Mesh validation errors: **0**
- Skinned meshes: **178**
- Skinned vertices: **141,310**
- FMDLs with active weighted bone influences: **126**
- Unique active bone names across those FMDLs: **189**
- Active names absent from every supplied SKL: **0**

The remaining FMDL has no active weighted skin influences in this audit; it is not counted as a skinned-model pairing.

## SKL candidate coverage

Decoded SKL record counts:

| SKL | Records |
|---|---:|
| body.skl | 175 |
| face.skl | 49 |
| hand_l.skl | 24 |
| hand_r.skl | 24 |
| boots.skl | 4 |
| referee_f_close.skl | 2 |
| referee_flag.skl | 7 |

Active-name coverage results across 126 skinned FMDLs:

- **109** FMDLs have exactly one SKL name-set candidate.
  - body.skl: 96
  - face.skl: 5
  - hand_l.skl: 3
  - hand_r.skl: 3
  - referee_f_close.skl: 1
  - referee_flag.skl: 1
- **17** FMDLs have more than one candidate.
- **0** FMDLs have no candidate.

The 17 ambiguous files are:
- card_red.fmdl, card_yellow.fmdl: hand_r.skl or body.skl
- glasses_01.fmdl through glasses_07.fmdl: body.skl or face.skl
- highneck.fmdl: body.skl or face.skl
- note_red.fmdl, note_yellow.fmdl: body.skl or hand_l.skl
- pen.fmdl: hand_r.skl or body.skl
- whistle_hand.fmdl: body.skl or hand_l.skl
- whistle_mouth.fmdl: body.skl or face.skl
- wristtaping_l.fmdl: body.skl or hand_l.skl
- wristtaping_r.fmdl: hand_r.skl or body.skl

## Interpretation

This is stronger than the Phase 178 whole-FMDL name-set candidate scan because it filters to bones that actually receive nonzero vertex weights. It confirms that all active influences can be resolved to at least one supplied SKL by name, and that 109 assets have a single name-set candidate.

It still does **not** prove intended pairing or bind correctness. In particular, the 17 ambiguous assets must not be assigned by guess. The manifest confirms that the skeletons and FMDLs are members of the same common package, and referee assets have their own directory/skeleton context; however, package co-membership alone does not disambiguate all common assets.

## Next validation gate

Before generating a skinned GLB:

1. Resolve intended SKL for every ambiguous FMDL using authoritative package/model usage context, not only bone-name overlap.
2. Validate every active influence's resolved SKL record and parent/index semantics.
3. Establish coordinate-basis and transform conversion using independent rest-pose landmarks.
4. Generate node-local transforms and inverse-bind matrices, then verify rest-pose parity and articulated deformation against a trusted reference.
5. Validate FTEX pixel decoding and material/texture assignment separately.

**No GLB was generated. No model was assigned to Master League. No APK or .Xsave was modified.**
