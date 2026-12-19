# KeeyX Phase 188 — End-to-End Model Integration and APK Release Gate

## Purpose

Consolidate the evidence for requested workstreams 1–7 and prevent a static reference asset or unverified conversion from being mistaken for a finished player model or release APK.

## Repository inspection

Inspected the current `main` tree, Android module configuration, native migration status, player asset manifests, and build workflow.

Confirmed:
- The native Android module is `app/`, application ID `com.keey.x`, Java 17, compile/target SDK 35, minSdk 26.
- The project has native GLB viewing dependencies (Filament/gltfio) and native player preview/viewer source files.
- `app/src/main/assets/players/fmdl_static_components/` contains 13 independently exported static GLB components.
- The component manifest explicitly says these are not an assembled or skinned player: no verified assembly transforms, SKL hierarchy, glTF joints, inverse-bind matrices, skin weights, FTEX decode, or FMDL shader/material binding.
- The component assembly report is a static multi-component reference only; it explicitly says it is not a complete player model and must not be registered as a finished player.
- `squad_registry.json` has a guard policy: no individual model is assigned until compatible GLB identity and position are verified. Its listed players remain pending rather than being mapped to arbitrary models.
- The migration status document says native feature parity is incomplete and no Android Gradle/device build has been certified.

## Workstream status

| Workstream | Evidence-based status | Release decision |
|---|---|---|
| 1. FMDL mesh and vertex influence mapping | Archive-wide structural mapping passed in Phase 179; exact intended pair/transform still not established for all models | Partial; no blanket conversion |
| 2. Coordinate and skeleton transforms | Name correspondence and sampled translation evidence exist; hierarchy/rotation/bind conversion remains unresolved | Blocked |
| 3. Skinned GLB export | Existing 13 GLBs are static components, not a skinned player; no proven Body v11 skinned export | Blocked |
| 4. Rest pose and animation | Reference GLB self-consistency and reference animation tests passed; no Body v11 converted GLB to test | Reference-only pass |
| 5. Textures and materials | FTEX pixel decoding and FMDL shader/material reconstruction not certified | Blocked |
| 6. Master League integration | Existing registry intentionally leaves individual model assignments pending; no verified identity-position model map | Blocked; guard retained |
| 7. APK build and device regression | Build workflow exists, but this session has no GitHub Actions workflow-dispatch capability and no local Gradle/Android SDK runtime. No new CI run or device install was performed | Not run |

## Important distinction

A passing test on `MessiPSG2021ALV.glb` only validates that reference file. It does not validate a Body v11 conversion. Static component GLBs also cannot be promoted to skinned players by registering them in the squad registry.

## Safe actions taken

- Preserve the current model-assignment guard.
- Keep all Body v11 source files and existing static GLBs unchanged.
- Keep `.Xsave` data and codec untouched.
- Do not insert unverified model IDs into the squad registry.
- Do not claim a new APK build, install, or device regression.

## Remaining prerequisites to complete 1–7

1. Obtain authoritative pairing/runtime evidence for the exact FMDL/SKL assets.
2. Finish coordinate, hierarchy, bind-space and inverse-bind conversion with a known-good same-source comparison.
3. Produce a skinned GLB and validate source rest-pose parity.
4. Validate known articulated poses.
5. Decode FTEX and reconstruct material/shader bindings.
6. Assign only verified player identities/positions in the registry and test the Master League viewer.
7. Run the existing GitHub Actions build workflow, inspect the artifact, then install and regress on a supported Android device.

## Final status

**The requested 1–7 end-to-end completion is not certified by this phase.** The remaining gates are technical, not confirmation steps. The correct result is to keep unverified assets out of Master League and avoid publishing an APK that has not been built and tested.

No GLB player model was generated or registered. No APK was built or released. No `.Xsave` was modified.
