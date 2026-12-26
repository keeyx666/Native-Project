# PHASE411 — PES18 Player 100117 uniform-stack pants-base diagnostic

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-Update`  
`main` remains unchanged.

## Selected diagnostic assembly

The earlier Polo-only / arm-extended preview is superseded as the preferred standalone diagnostic by:

- GLB: `pes18-player-100117-uniform-stack-pantsbase-face-hair-diagnostic.glb`
- Size: 1,619,484 bytes
- SHA-256: `c6a0735e90410e1cf4405351f8345a87d642820f1ed7f2f1cdd5bca1622602a0`
- 12 meshes, 12,077 vertices, 15,202 triangles
- 7 skin palettes
- 97 rig/helper nodes + 12 mesh nodes = 109 glTF nodes

The GLB container, JSON/BIN chunk lengths, buffer-view/accessor bounds, mesh/material/accessor references, node indices, skin joint indices and inverse-bind accessor counts pass offline structural checks.

## Source stack

| Layer | Source | Decoded source SHA-256 | Vertices | Triangles |
|---|---|---|---:|---:|
| Shirt id 0 | DT32 `common/character1/model/character/uniform/nocloth/shirt_in.model` | `03e97c501c10d52e38d869107834014c93c52f5a56ae295141b31294d9a4c564` | 1,062 | 1,854 |
| Pants base candidate | DT35 `common/character0/model/character/uniform/nocloth/pants_014.model` | `620fad7071a1fc5268ef1ed37a2e02bfcc5a5f774b6e93584fa4e03acd8b24fc` | 3,840 | 1,912 |
| Pants sub for shirt id 0 | DT32 `common/character1/model/character/uniform/nocloth/pants_in_sub.model` | `4e38ac433d7c623499d84810520892a65afc11780c9cbc31754d7b2310554207` | 466 | 718 |
| Long socks id 1 | DT32 `common/character1/model/character/uniform/nocloth/socks_long.model` | `59f62394114b57ab7f3ec3d08f09e9c4e29c5f299602c820f079fc9a174cf23a` | 1,512 | 2,632 |
| Arms | DT32 `common/character1/model/character/body/arm.model` | `cf39acedbcdb2cb55182dd30c467c740ea0d5fb971bd9ebb602e476af80e578b` | 1,142 | 1,840 |
| Arm skin diffuse | DT32 `common/character1/model/character/body/skin_bsm_1.dds` | `07f29557ac96266899582f1c6d778378b590aacf5b2f122ef5d360803e1d882d` | — | — |
| FACE Player Appearance 100117 | DT36 `face_high_x360.model` | `a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7` | 2,178 | 3,998 |
| HAIR Player Appearance 100117 | DT36 `hair_high_x360.model` | `8ed8e801db641084cf6f5c215860d136776d67d913a597a4b2ed4c66d0baea5d` | 1,877 | 2,248 |

The uniform configuration explicitly selects shirt id 0 as `shirt_in + pants_in_sub`, and socks id 1 as `socks_long`. The extra `pants_014` model is a diagnostic base-layer candidate sourced from DT35; it is not claimed as the exact retail `pants.model` path or assigned to a team-specific uniform ID.

## Why pants_014 was selected

DT35 CPK is pinned to SHA-256 `39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51`. The cross-CPK extractor recovered all 17 numbered pants candidates and the strict MODEL v19 validator accepted 16; `pants_001` is retained but the strict validator rejects its non-unit normal/tangent field 16. No normalization or source rewrite was applied.

All 17 use the same 9-name pants base palette. The selected higher-detail `pants_014` candidate has 3,840 vertices, 1,912 triangles and fully normalized skin weights. Its shared inverse-bind matrices with DT32 `pants_in_sub` were compared by bone name:

| Shared bone | Maximum absolute matrix-element delta |
|---|---:|
| `dsk_hip` | 0 |
| `dsk_hem_f_l` | 1.0477378964424133e-9 |
| `dsk_hem_o_l` | 7.450580596923828e-9 |
| `dsk_hem_ba_l` | 1.043081283569336e-7 |
| `dsk_hem_i_l` | 0 |
| `dsk_hem_f_r` | 0 |
| `dsk_hem_o_r` | 0 |
| `dsk_hem_ba_r` | 0 |
| `dsk_hem_i_r` | 0 |

Maximum delta is `1.043081283569336e-7`, below the comparison tolerance `5e-5`. The base model overlaps `pants_in_sub` at the waist (Y 0.884–0.910) and `socks_long` at the lower end (Y 0.572–0.616). The source matrices were retained unmodified. This resolves the visible lower-body gap in the diagnostic render; it is not by itself proof of retail runtime compatibility.

## Rest-pose checks

| Layer | Maximum vertex drift |
|---|---:|
| Shirt | 1.1181180452624062e-6 |
| Pants base | 4.03650369351638e-7 |
| Pants sub | 4.291994217808792e-7 |
| Socks | 4.267718373682228e-6 |
| Arms | 1.3214845286692312e-6 |
| FACE | 1.07574626618534e-5 |
| HAIR | 4.0300070979224604e-5 |

Rig hierarchy recomposition maximum absolute error: `8.881784197001252e-16`.

## Native Aset 3D integration

The native preview metadata, UI copy and unit test have been updated to pin:
- The new GLB file name and SHA-256.
- Shirt, pants_014 base, pants_in_sub, socks_long, arms, skin diffuse, FACE and HAIR source hashes.
- The fact that pants_014 and pants_in_sub match on all 9 shared inverse-bind matrices.

Entry: `Mod & Aset → Aset 3D → PES 2018 Player 100117`. The screen opens Android's file picker; the GLB is a separate download and is not embedded in the APK. Production player assignment remains fail-closed.

## Remaining production gates

1. The body and uniform meshes are generic; only FACE/HAIR are pinned to Player Appearance 100117. A player-specific body identity match is not established.
2. Uniform diffuse/atlas textures and club identity are unresolved. The shirt and pants use neutral placeholder colors; no team crest, sponsor, number or club color is claimed.
3. No boots or accessory models are paired. The sock/leg geometry ends around the ankle area.
4. Arm meshes end at the wrists; complete hand/palm/finger geometry is not included.
5. One small HAIR mesh (4 vertices, 2 triangles) has no source skin weights and remains static.
6. GANI facial/eye animation has not been run end-to-end in the Filament viewer. Retail PES render-parent parity and device runtime deformation are not proven.
7. No physical Android device test has been completed.

This is the best current source-pinned uniform-stack diagnostic preview, not a finished match-ready production player.
