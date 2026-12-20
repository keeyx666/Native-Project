# PHASE349 — ARM FMDL to PES21 Animated-Rig Weight Map

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base: PHASE348 merged to main  
Source archive: `New.Body.Global.Model.v11.zip`

## Objective

Cross-check every non-zero ARM mesh influence against the PES21 body animation rig, while preserving the full render/skin skeleton and original FMDL weights.

## 1. Source integrity and parser coverage

The exact uploaded archive and the extracted source members were re-read:

| Source | SHA-256 |
|---|---|
| `New.Body.Global.Model.v11.zip` | `177d7350c27326b4b0f42c0d35ed165babb029cc16d6824985c3ed63fb6ca84a` |
| `common/arm.fmdl` | `805fc5b9035c8614c6801668498e09208643fafc6b04eb7d7e76f6628a6248be` |
| `common/body.skl` | `1202802a485a728a87fbe672bc83a1bf5acbef6ef2833600d85e75880f949070` |

- ARM mesh: 1,690 vertices, 3,146 triangles.
- Render/skin skeleton: 175 named bones.
- Active ARM influences: 18 distinct source bones.
- Every source vertex's four raw weight lanes sum to 255; normalized influence mass sums to 1 per vertex.

## 2. Two-skeleton distinction

The PES21 import reference describes two separate skeleton poses:

1. Render/skin bind: the common package `body.skl` pose in which FMDL meshes and weights are authored.
2. Animation bind: the body animation rig represented by `body_anim_skel.ask` and the 20 body joints addressed by body GANI tracks.

The animation reference explicitly separates the render and animation bind poses and describes a per-bone render-to-animation alignment. It also documents that helper bones are not independently driven by body GANI tracks. This is important: the render skeleton should not be replaced with the animation skeleton without a correct authoring-to-animation bind bake.

Reference inspected: `zocram4cc/GameplayFootball`, pinned commit `efd50d91c71947ab85974ddccbf224514eeab32f`, files `docs/PES21_IMPORT.md` and `tools/pes21_import/retarget.py`. This is a community implementation/reference, not a Konami engine trace for the exact uploaded package.

## 3. Exact active ARM influence map

All 18 active source bones resolve to six core animated body nodes:

| Source FMDL bone | Animated body bone | Animation node |
|---|---|---|
| `sk_upperarm_l` | `sk_upperarm_l` | `left_shoulder` |
| `sk_upperarm_r` | `sk_upperarm_r` | `right_shoulder` |
| `dsk_upperarm_skin_t_l` | `sk_upperarm_l` | `left_shoulder` |
| `dsk_upperarm_skin_l` | `sk_upperarm_l` | `left_shoulder` |
| `dsk_upperarm_skin_t_r` | `sk_upperarm_r` | `right_shoulder` |
| `dsk_upperarm_skin_r` | `sk_upperarm_r` | `right_shoulder` |
| `sk_forearm_l` | `sk_forearm_l` | `left_elbow` |
| `dsk_elbow_l` | `sk_forearm_l` | `left_elbow` |
| `dsk_forearm_t_l` | `sk_forearm_l` | `left_elbow` |
| `dsk_forearm_l` | `sk_forearm_l` | `left_elbow` |
| `sk_forearm_r` | `sk_forearm_r` | `right_elbow` |
| `dsk_elbow_r` | `sk_forearm_r` | `right_elbow` |
| `dsk_forearm_t_r` | `sk_forearm_r` | `right_elbow` |
| `dsk_forearm_r` | `sk_forearm_r` | `right_elbow` |
| `sk_hand_l` | `sk_hand_l` | `left_hand` |
| `dsk_wrist_l` | `sk_hand_l` | `left_hand` |
| `sk_hand_r` | `sk_hand_r` | `right_hand` |
| `dsk_wrist_r` | `sk_hand_r` | `right_hand` |

The source influence mass, summed over all vertices, is conserved at 1,690.0:

| Animated node | Influence mass |
|---|---:|
| `left_shoulder` | 346.564706 |
| `right_shoulder` | 346.564706 |
| `left_elbow` | 490.333333 |
| `right_elbow` | 490.333333 |
| `left_hand` | 8.101961 |
| `right_hand` | 8.101961 |

## 4. Parent-chain validation

Using the PHASE348 combined render-parent candidate, every active weighted bone reaches its mapped animated bone by following the render-parent chain:

- upperarm skin helpers → `sk_upperarm_l/r`;
- forearm twist/elbow helpers → `sk_forearm_l/r`;
- wrist helpers → `sk_hand_l/r`.

Result: 18/18 active bones have an explicit render-parent entry, 18/18 reach their mapped animation bone, and there are no unaccounted active weight lanes.

This supports a two-layer runtime design: keep the original 175-joint render/skin skeleton and its FMDL weights, then drive the six core animated nodes relevant to this ARM mesh. Helper joints retain their render-local transforms and inherit movement through the render hierarchy. Do not merge helper influences into one joint unless the necessary bind-pose bake is applied and independently validated.

## 5. Bind-transform observations

The exact `body.skl` matrices show that some helper bones have non-identity offsets/rotations relative to their mapped animated bone. Examples include elbow and wrist helpers. Therefore, copying a master bone's inverse-bind matrix onto every helper would not be justified.

The parent-chain approach preserves each helper's own local transform and original inverse bind. Animation should propagate through the helper hierarchy; the render-to-animation pose alignment still needs to be applied consistently to the animated core bones.

## 6. Validation limits and next gate

Not available in the uploaded Body v11 archive:
- a body `.gani` motion sample;
- the original `body_anim_skel.ask` binary;
- a PES21 runtime pose capture.

Not performed:
- decoding a real PES21 body GANI and evaluating a known frame;
- independent render-to-animation alignment reconstruction for this exact model;
- frame-by-frame deformation comparison against PES21;
- independent matrix/coordinate-basis validation.

**Decision:** preserve the 175-joint diagnostic GLB and all original source weights. Do not promote the model to production. Next phase must acquire or use an authorized PES21 animation sample and reconstruct the render-to-animation alignment, then compare at least a neutral frame and a known arm-motion frame. The archive itself is not sufficient to complete that validation.

## Project impact

- Original ZIP, FMDL, SKL, and all source bytes unchanged.
- No production GLB replaced or promoted.
- No Android runtime, player assignment, Master League data, or `.Xsave` changed.
- Added a machine-readable audit: `PHASE349_ARM_TO_PES21_ANIMATION_RIG_MAP.json`.

## References

- PES21 import and two-skeleton explanation: https://github.com/zocram4cc/GameplayFootball/blob/efd50d91c71947ab85974ddccbf224514eeab32f/docs/PES21_IMPORT.md
- Animation rig mapping and helper resolution: https://github.com/zocram4cc/GameplayFootball/blob/efd50d91c71947ab85974ddccbf224514eeab32f/tools/pes21_import/retarget.py
- PHASE348 combined render-parent candidate: `docs/phases/PHASE348_COMBINED_PES_RENDER_PARENT_DIAGNOSTIC_GLB.md`
