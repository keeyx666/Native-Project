# PHASE410 — PES18 Player 100117 arm-extended diagnostic and cross-CPK uniform candidates

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Update`  
`main` was not modified.

## Arm-extended diagnostic preview

The PHASE409 Polo + FACE + HAIR assembly is superseded as the active diagnostic file by:

- GLB: `pes18-player-100117-polo-face-hair-with-arms-diagnostic.glb`
- Bytes: 1,610,140
- SHA-256: `0d3a8a7de86947979101bfa1c6168fa4e920bfb3b33c7d8a8fece0190efc38f9`
- 9 meshes, 9,144 vertices, 13,037 triangles
- 86 rig/helper nodes
- Separate source skins retained for Polo/body (38 bones), arms (16), FACE (38), HAIR (6)

### Exact sources

| Component | Source | Decoded/source SHA-256 |
|---|---|---|
| Generic Polo/body | DT32 `common/character1/model/character/parts/polo_shirt/polo_shirt.model` | `c1f7e680dddaa4a4f9c97835e991aa30bcc27780e4bfbc751252d3c867be8c75` |
| Generic arm geometry | DT32 `common/character1/model/character/body/arm.model` | `cf39acedbcdb2cb55182dd30c467c740ea0d5fb971bd9ebb602e476af80e578b` |
| Arm skin diffuse | DT32 `common/character1/model/character/body/skin_bsm_1.dds` | `07f29557ac96266899582f1c6d778378b590aacf5b2f122ef5d360803e1d882d` |
| FACE 100117 | DT36 `common/character0/model/character/face/real/100117/face_high_x360.model` | `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7` |
| HAIR 100117 | DT36 `common/character0/model/character/face/real/100117/hair_high_x360.model` | `8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d` |

Rest-pose max vertex drift: Polo/body `3.234535166041219e-6`; arm `1.3214845286692312e-6`; FACE `1.07574626618534e-5`; HAIR `4.0300070979224604e-5`. Hierarchy recomposition max absolute error: `8.881784197001252e-16`.

One small HAIR mesh (4 vertices / 2 triangles) has no source skin weights and remains static. The arm geometry in this assembly stops at the wrist; there is no integrated palm/finger mesh. A separate uniform glove candidate with hand bones has been found, but is not yet integrated.

## DT35 uniform source candidates recovered

Cross-CPK source search examined hash-pinned CPKs from release `leeyx-body-v11`:

- DT13 SHA-256 `83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766`
- DT30 SHA-256 `6e2099f7322df8931ea14697804902e5c06a1401df020f139ac1dd586aa52f46`
- DT33 SHA-256 `9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032`
- DT34 SHA-256 `bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4`
- DT35 SHA-256 `39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51`

Five source models were found in DT35 under `common/character0/model/character/uniform/nocloth/` and decoded/extracted without source rewriting:

| Model | Vertices | Triangles | Bone palette | Weight validation | Decoded MODEL SHA-256 |
|---|---:|---:|---:|---|---|
| `sleeve_short_001.model` | 533 | 858 | 15 | complete; sum 1.0 | `cba8f647cb359d6e5ddca795888470611c1232fa527028226542386215c34a3f` |
| `sleeve_short_cap_001.model` | 676 | 992 | 15 | complete; 0.999861–1.0 | `ca9b7381f26cf73cbd1a257445c3255328e0f766b9f40da7709aacb2d24ed301` |
| `sleeve_short_tight_001.model` | 567 | 858 | 15 | complete; 0.999914–1.0 | `57dcfd82f38c1006c6d1147781e41a49a76aea85308355ec6e9ef738dae23416` |
| `sleeve_short_cap_tight_001.model` | 633 | 932 | 15 | complete; 0.999874–1.0 | `5331d806b2198d257b3fc00506c25cba75630086744f347798633401b7bc1b82` |
| `sleeve_glove.model` | 772 | 1,376 | 26 | complete; 0.999848–1.0 | `6a7ceb9adcbc49ed5729049ad40af2d3b2b68d47b3d2c17965933fa467c76e1f`

All five pass the strict PES MODEL v19 structural validator. The glove palette includes `sk_hand_l`, `sk_wrist_l`, and forearm/upper-arm bones. This is evidence of rig references, not proof that the mesh contains complete palms/fingers.

### Compatibility gate — keep these as candidates

The five meshes are in the `character0` path. The Polo body currently used in the diagnostic is in `character1`. A shared-name inverse-bind comparison was run both against inverse transforms from DT32 `body.skl` and against the active Polo MODEL inverse-bind matrices:

- Against `body.skl`: the short-sleeve variants have 13 common palette names, with 11/13 within a max-absolute tolerance of \(5\times10^{-5}\); the glove variant has 16 common names, with 14/16 within tolerance. The two `dsk_deltoid_l/r` differences to `body.skl` are approximately 0.009000 / 0.008979.
- Against the active Polo MODEL: those same two deltoid matrices differ by approximately 0.406461 / 0.406445. This is a material bind mismatch for a shared skin skeleton, even though all five files pass structural MODEL v19 validation.

Therefore none of these `character0` parts is merged into the current Polo assembly. They must retain their original matrices; overwriting them to match the Polo model would falsify source bind data. A separate character0 body/rig crosswalk is required. Numeric details are recorded in `BIND_COMPATIBILITY_AUDIT.json` alongside the extracted model candidates.

The exact literal names `pants.model`, `collar.model`, `sleeve.model`, and `referee_collar.model` were not found by basename in the inspected DT13/30/33/34/35 inventories. DT35 does contain numbered families such as `pants_001…017.model` and `collar_001…116.model`, plus sleeve variants; those still need mapping to the uniform configuration IDs. They are not automatically substitutes for the unresolved DT32 paths.

DT32 also has alternate body-directory DDS candidates for seven texture basenames referenced by the uniform configuration. The file locations and hashes are recorded in the DT32 source pack; the paths have not been rewritten or substituted in the configuration.

## Native app metadata

The native Aset 3D preview metadata/test now pin the arm-extended GLB filename, GLB SHA-256, arm MODEL SHA-256 and skin diffuse SHA-256. The app still asks the user to select the separate GLB file from device storage; the GLB is not embedded in the APK. The production player registry remains fail-closed.

## Still not production-ready

1. The body/Polo mesh is generic, not proven identity-specific geometry for PlayerAppearance 100117.
2. No team match kit, atlas/texture slot mapping, shorts, socks, or boots/accessory set is resolved.
3. Current assembly ends at the wrists; hand/glove candidate compatibility is not cleared.
4. The character0 uniform candidates are not merged because of the measured deltoid bind-matrix outliers.
5. Retail PES renderer parent/bind parity is still a candidate, not proven.
6. GANI blink/face animation has not been played end-to-end in Filament.
7. No physical Android device validation has been completed.

The GLB is an improved, source-pinned diagnostic preview. It must not be represented as a finished, match-ready PES player.
