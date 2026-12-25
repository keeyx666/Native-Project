# PHASE401 — PES18 X360 Face Animation Source Pack App Integration

Date: 26 December 2026 (Asia/Jakarta)  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-PES-New`  
Parent checkpoint: `bfc5a757bb6d55ec6509c8a2559ae4a903d06538`

## Outcome

**Source extraction: PASS. App-side source access and catalog integration: implemented. Player-face playback: BLOCKED and fail-closed.**

This phase builds on PHASE399/400 rather than repeating their CPK inventory or the 181-clip extraction. It registers the pinned DT13 source archive in the app's verified Release downloader, exposes it under Mods → Aset 3D and Settings → Aset, and bundles the clip inventory plus explicit FRIG-to-ASK channel crosswalk as app metadata.

## Pinned source

- Release: `leeyx-body-v11`
- Asset: `dt13_x36.cpk`
- Size: 25,397,832 bytes
- SHA-256: `83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766`
- CPK inventory: 376 entries; all payload bounds and stored/extract sizes validated.
- Extraction workflow: run `51827103051`, artifact `17864623377`; 184 selected files (181 GANI, two ASK, one FRIG).

## Recovered rig

- 166 Face Base clips and 15 Face Add clips (181 total).
- Animation/render ASK: 31 named bones.
- FRIG: 32 units and 59 channels (root plus 31 bone units).
- Mapping uses FRIG's explicit per-unit bone/channel index arrays joined to ASK bone records. Channel index is not interpreted as bone index.

## App integration

- `ReleaseAssetManager` now includes `dt13_x36.cpk` as asset 23 with exact size/SHA and a corrected release byte total.
- Aset 3D presents a PES2018 X360 Face Animation source card with progress, cached-state detection and SHA-256-verified download.
- `KxPes18X360FaceAnimationSource` separates source availability from playback readiness.
- The app asset pack contains a manifest, the 181-clip inventory and the 59-row FRIG/ASK crosswalk.
- Java unit tests verify the release pin, source counts and closed playback gate.

## Runtime boundary

Playback is deliberately not enabled:
- The current Filament match GLB uses a 16-joint placeholder, not the 31-bone face rig.
- A FACE v19 100013 candidate has 40 bones and 2,258 vertices; blink/jaw/brow/mouth probes to date are synthetic only.
- The ASK 32×4 block has no proven transform semantics or row-to-FRIG-unit binding.
- GANI timing/component interpretation and animation/render ASK lower-lip rest-position discrepancy remain unresolved.
- No real GANI clip has yet driven validated deformation of the matching player face mesh.

Therefore `playback_ready=false` and `actual_gani_driven_face_deformation_validated=false` remain mandatory. Do not map the 31 source bones onto the unrelated 16-joint match placeholder.

No production GLB, roster assignment, XSave, or main branch is modified.
