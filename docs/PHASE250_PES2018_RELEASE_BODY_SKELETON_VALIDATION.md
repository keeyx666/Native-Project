# PHASE250 — PES2018 Release Body Skeleton Validation

## Source and provenance
- Repository branch: `main`
- Source: Release CPK inventory workflow run #11
- Workflow run: https://github.com/keeyx666/Native-Project/actions/runs/50486931589
- Artifact: `pes2018-cpk-inventory` (artifact ID `17308944036`)
- Extracted candidate: `common/character1/model/character/body/body.skl`
- Source size: 3,246 bytes
- Source SHA-256: `114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e`

## Decode and structural validation
The repository parser `tools/pes_model/pes2018_wesys_skl_parser.py` decoded the WESYS wrapper (zlib payload at byte offset 16) and emitted `body-skeleton.json`.

- Decoded payload: 5,240 bytes
- Decoded SHA-256: `e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a`
- Header: big-endian, magic 12, 76 bones, 56-byte records
- Unique bone names: 76
- Parent indices: all in range
- Parent chains: acyclic
- Float payloads: finite
- Root records: 47

## Integration gate — NOT APPROVED
The following are still unverified and must not be inferred from structural parsing:
- Equivalence of the parsed hierarchy to the renderer's expected hierarchy
- Semantics and coordinate convention of the 12 float values per bone
- Correct global transforms and inverse-bind matrices
- Skin weights and vertex-to-bone mapping for the target body mesh
- Player identity / roster mapping and model variant selection
- Runtime animation compatibility and visual correctness on Android

**Result:** this Release-derived skeleton is a validated structural candidate, not a production-ready player model. Do not generate or ship GLB assets, bind meshes, or replace player visuals from this skeleton until every integration gate above is independently verified against matching mesh and animation data.

## Next safe integration step
Pair this exact skeleton with a matching body mesh and its skinning data from the same asset family. Build a read-only comparison report for bone names, indices, weights, coordinate transforms, and animation references before enabling runtime loading. Keep the current player rendering path unchanged until that report passes.
