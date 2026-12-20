# PHASE338 — Body Global Model v11 Branch Cross-Check and ARM GLB Revalidation

Date: 2026-12-20  
Repository: `keeyx666/Native-Project`  
Base inspected: `main` (`13c7fc1c322b7fcc11aa10ea1350e2d412669f31`)  
Source archive: `New.Body.Global.Model.v11.zip`

## Purpose

Continue the existing Body v11 work from the current repository state. Inspect every repository branch before applying any candidate conversion. This phase explicitly revalidates the locally generated ARM GLB candidate against the repository's existing hierarchy and transform gates. It does not modify the uploaded ZIP or any source FMDL/SKL data.

## Full branch sweep

All 14 branches returned by the repository branch API were inspected. Main-relative comparisons and the relevant file changes are summarized below.

| Branch | Relation to `main` | Body/model decision |
|---|---:|---|
| `main` | baseline | Current integration base. Contains the native Body v11 downloader, asset manifest, static component GLBs, and current model audit phases. |
| `feature/body-v11-native-integration` | 7 ahead / 1 behind; **tree identical** to `main` (`59d20feadf7d138f8e78f0256d7fb6d55a496ad0`) | Already represented in `main`; no duplicate merge required. |
| `feature/body-v11-asset-downloader` | 9 ahead / 1,021 behind | Contains earlier downloader work. Main has the downloader/manifest; current downloader blob is `cf3fc2657fa89798e652e83cbe3ff3d518f9a645`, while this branch carries an older implementation. Do not merge this stale branch wholesale. |
| `phase335-body-v11-arm-skinning-gate` | 1 ahead / 0 behind; one added Markdown gate file | Relevant branch. Its `PHASE335_BODY_V11_ARM_FMDL_SKINNED_GLB_GATE.md` correctly records that render hierarchy and transform semantics remain unresolved and export is blocked. |
| `feature/ml-index-ui` | 143 ahead / 996 behind; 248 changed files | Contains an older/diverged project snapshot and renamed legacy FMDL audit documents; no newer authoritative ARM transform or render-parent proof. Do not merge wholesale. |
| `feature/pes18-cpk-toc-mapper` | 0 ahead / 1,016 behind | Stale relative to main; no new ARM hierarchy evidence. |
| `chatgpt-access-check` | 3 ahead / 1,039 behind | No Body/FMDL/SKL file changes. |
| `ci/postgres16-clean-install-audit` | 1 ahead / 2 behind | Only unrelated clean-install CI change. |
| `feature/email-cloud-sync` | 166 ahead / 999 behind | No Body/FMDL/SKL paths in the changed-file comparison. |
| `feature/manual-wallet-topup` | 40 ahead / 50 behind | No Body/FMDL/SKL paths in the changed-file comparison. |
| `fix/all-rank-gm-entry-atomic` | 42 ahead / 50 behind | No Body/FMDL/SKL paths in the changed-file comparison. |
| `fix/music-overlay-cassette-sync` | 5 ahead / 976 behind | No Body/FMDL/SKL paths in the changed-file comparison. |
| `rapikan-repo` | 2 ahead / 1,108 behind | Large stale repository-formatting branch; no Body/FMDL/SKL changes in comparison. |
| `ui/ml-header-logo-video-reference` | 1 ahead / 975 behind | One UI `GameShell.java` change only; no Body/FMDL/SKL evidence. |

### Branch application result

- The Body v11 native integration branch has the exact same Git tree as `main`; its changes are already present.
- The downloader branch is older and must not overwrite the current downloader.
- The only branch carrying a newer, directly relevant Body v11 result is `phase335-body-v11-arm-skinning-gate`. Its result is a **fail-closed export gate**, not an approved GLB.
- No other branch contains a newer validated skinned GLB for this exact archive pair.

## Source package recheck

- ZIP size: **62,480,376 bytes**.
- SHA-256: `177d7350c27326b4b0f42c0d35ed165babb029cc16d6824985c3ed63fb6ca84a`.
- ZIP entries: **194 total entries** (163 files plus directory entries).
- File payload: **75,386,804 bytes**.
- Package inventory: **127 FMDL**, **7 SKL**, **17 FTEX** files.
- Selected pair: `common/arm.fmdl` + `common/body.skl`.
- `arm.fmdl`: 89,957 bytes, 20 embedded bone names, one mesh, 1,690 vertices, 9,438 face indices / 3,146 triangles.
- Active influences resolve through the FMDL bone group to 18 uniquely named joints; all 20 embedded names resolve uniquely in the 175-record `body.skl`.
- Every vertex's four raw weight lanes sum to 255.
- The archive has no file named `body.fmdl` or `torso.fmdl`; this does not prove that clothing meshes cannot cover torso areas, but this package does not include a single monolithic body FMDL under those names.
- Referenced `arm_nrm.tga`, `arm_srm.tga`, and `arm_trm.tga` files are not present in the ZIP. The GLB candidate therefore has only a neutral placeholder material.

## Revalidation of the local ARM GLB candidate

A GLB candidate was generated in the local work directory during the prior attempt. Its parser/container structure can be read, but the previous `PASS` label overstated what the conversion proved. It is now classified as:

**`DIAGNOSTIC_ONLY_NOT_RELEASE_APPROVED`**

Reasons:

1. The exporter has an inline `RENDER_PARENT` table. Its use for this exact PES16 Body v11 pair has not been established by an authoritative runtime trace or a trusted export of the same pair.
2. The exported 175-joint tree mixes **85** entries from that candidate table, **60** SKL-parent fallbacks, **29** SKL-root fallbacks, and **one** candidate render root. Fallback nodes are not evidence of the actual engine hierarchy.
3. The exporter treats the SKL 3×4 matrices as joint world transforms and obtains inverse-bind matrices by inverting those same matrices. The exact matrix convention and relationship between FMDL mesh coordinates and SKL reference transforms remain open under PHASE181/184/257/335.
4. The bind-pose CPU check is circular: with `inverseBind = inverse(candidateWorld)`, `candidateWorld * inverseBind` is the identity by construction. This verifies arithmetic consistency of the chosen matrices, not independent source-to-GLB rest-pose parity.
5. Translating `sk_forearm_l` by 0.025 m and checking that weighted vertices move is a synthetic smoke test. It does not validate against a known PES animation pose or a trusted runtime deformation.
6. Opening the GLB in a scene loader proves structural readability only; it does not prove correct joint placement, shoulder attachment, matrix basis, or deformation.

The prior candidate file and builder script are retained as diagnostic work products only. They must not be assigned to a player, committed as a production asset, used by the Android runtime, or presented as a validated skinned model.

## Existing evidence gates honored

- PHASE181: SKL-to-GLB transform convention remains unresolved; the similar-name reference GLB is not proven to originate from this Body v11 pair.
- PHASE184: glTF standard mechanics are known, but PES-specific pairing, matrix convention, mesh-space basis, inverse-bind construction, and known-pose validation remain unproven.
- PHASE185: `arm.fmdl + body.skl` is an investigation candidate, not an authoritative runtime pair.
- PHASE186: exact-name and numeric rotation-orthonormality checks pass, but they do not prove pairing or coordinate basis.
- PHASE187: FMDL-local parents and full SKL parents are different index spaces; neither array can be copied directly into the final glTF hierarchy.
- PHASE258: external PES2018 render-parent data is candidate display metadata, not proof of the exact PES16 runtime skeleton hierarchy.
- PHASE335 Body gate: export remains blocked until attachment/render hierarchy and transform semantics are demonstrated.

## Correct next gate

1. Find an authoritative render/attachment hierarchy for the exact Body v11 PES16 skeleton or an engine/runtime trace showing where `arm.fmdl` attaches to its shoulder parents.
2. Determine whether the FMDL positions and SKL reference matrices share the same model-space basis, origin, handedness, and vector/matrix multiplication convention.
3. Derive node-local transforms and inverse-bind matrices from independent evidence, not by setting an arbitrary matrix and inverting it.
4. Compare the resulting rest pose to a trusted export/runtime image or numeric vertex reference.
5. Run a known articulated pose through the same verified hierarchy and compare expected deformed vertices.
6. Only then export and release the skinned GLB, preserving positions, normals, UVs, triangle indices, and all source influences.

## Project impact

- No source FMDL, SKL, FTEX, CPK, or FPK bytes changed.
- No Android runtime asset, APK, player assignment, Master League data, or `.Xsave` was changed.
- No unverified GLB was promoted.
- The exact source archive hash remains unchanged.


## PHASE340 correction — source skeleton generation

The earlier provisional PES16 label must not be inferred from the archive directory component `Assets/pes16`. A byte-level comparison against the extracted PES-version reference skeletons has now established that this archive's `body.skl` is **byte-identical to PES21**:

- Source archive member size: 12,560 bytes.
- Header: `(magic=12, bone_count=175, record_size=56)`.
- Local SHA-256: `1202802a485a728a87fbe672bc83a1bf5acbef6ef2833600d85e75880f949070`.
- Git blob SHA-1 of the extracted local member: `2d3a89a8e0122e853f14dee7b3ea07b8bd066546`.
- Exact reference: `the4chancup/unlimited-tool-works/resources/skeletons/pes21/body.skl`, Git blob SHA-1 `2d3a89a8e0122e853f14dee7b3ea07b8bd066546`.

The reference inventory documents PES16 body skeletons as 70 bones and PES21 as 175. The exact byte match establishes the version identity of this `body.skl` file as PES21, notwithstanding the archive's `Assets/pes16` path. See PHASE340 for the full method and the remaining render-hierarchy gate.

This correction does not by itself prove the version identity of every FMDL/FTEX member or authorize a production GLB. The diagnostic GLB remains blocked.
