# PHASE397 — PES2018 X360 GANI Track-Unit / Face-Rig Mapping Gate

Date: 25 December 2026  
Repository: keeyx666/Native-Project  
Working branch: `KeeyX-PES-New`  
Code checkpoint: `a3f2de2a15003e2828d8c643aecbecd8694d42c4`

## Outcome

**GANI structural decoding is proven for three PES2018 X360 demo clips. Player-face animation remains BLOCKED because the matching face ASK/FRIG rig and a player-face GANI clip are absent from the already-audited source samples.**

Machine-readable report: `assets/pes18-x360-model-audit/x360-gani-track-unit-face-rig-gate.json`.

## Existing source evidence reused

This phase reuses the corrected PHASE391 MINI.PATCH artifact (run `51730427714`, artifact `17826668470`). It does not repeat the `content.rar` integrity audit, the 983 child-CPK TOC audit, or player 100013 FACE extraction.

| Package | CPK entries | Relevant content | Missing face-animation bridge |
|---|---:|---|---|
| `PATCH/dt80_100U_x36` | 4,763 | 3 demo `.gani`, 60 `.model` | 0 `.ask`, `.frig`, `.mtar`, `.skl` |
| `PATCH/etc` | 145 | 1 `body.skl` | 0 `.ask`, `.frig`, `.gani`, `.mtar` |
| `PATCH/face` | 619 | 110 nested face CPK paths, 55 top-level `.model` | 0 separately named face rig/clip files |
| `PATCH/kit` | 6,521 | 1 `body.skl` | 0 `.ask`, `.frig`, `.gani`, `.mtar` |

PHASE391 already records all 110 nested face child CPK TOCs without separately named `.skl`, `.ask`, `.frig`, `.gani`, or `.mtar` assets. That result is reused, not re-run.

The three GANI files are under `common/demo/anime/FoxAnim/FixDemo/Animations/` and are identified as Audi yell demo clips. They are not player-face clips.

## Channel mapping safeguard

The X360 parser preserves track hashes and channel indices verbatim. It does not map channel indices directly to the 40 FACE bones.

PES GANI format research warns that `ChannelIndex` is a track-unit index, not a bone index, and that `.frig` maps units to bones. Its worked example is a PES body rig, so it is a cross-version/body-format warning—not direct proof of the X360 FACE mapping. See [ResHax — PES GANI/MTAR reader and ChannelIndex mapping](https://reshax.com/topic/19597-pes-gani-mtargani-reader-with-the-clip-name-map-4105-of-4389-named/). The open-source [pes-gani reader](https://github.com/jhnzbdev/pes-gani) also describes its decoder as verified against PES2021, with PES2019/2020 compatibility not yet tested.

**Implementation rule:** keep channel indices and group hashes as opaque identifiers until the matching same-source X360 FACE ASK/FRIG data is decoded and validated. No 1:1 index-to-bone mapping is permitted.

## Validated parser state

The three previously extracted demo clips pass structural parsing and SHA-256 provenance checks: 18 track groups and 20 channel descriptors per sample. The parser records packed quaternion/vector keys and retains an unresolved anomaly: 18 of 20 channels per sample end with a decoded key after the declared frame count. It does not silently clip those keys or approve runtime timing.

The Native workflow on code checkpoint `a3f2de2a15003e2828d8c643aecbecd8694d42c4` completed **SUCCESS**, including the eight GANI tests and debug APK build. MINI.PATCH workflow run [51756503501](https://github.com/keeyx666/Native-Project/actions/runs/51756503501) was still in progress when this document was committed; its final outcome must be verified from Actions.

## Gates still closed

- Same-version X360 face animation source provenance.
- Face ASK skeleton decoded.
- Face FRIG unit-to-bone mapping decoded.
- Player-face GANI clip decoded.
- Track units mapped to the 40-bone FACE rig.
- Terminal key/frame timing semantics validated.
- Real clip-driven non-neutral face deformation validated.
- Production GLB approved.

## Required source to finish

Preferred input: exact `dt13_x36.cpk` from a legally obtained PES2018 Xbox 360 game image. A different CPK is acceptable only if its own platform/version and source hash establish that it is the matching PES2018 X360 face-animation source.

It must contain or expose `face_anim_skel.ask`, `face_render_skel.ask`, `face_skel.frig`, and at least one player-face `.gani` clip (or a documented equivalent). Preserve the original CPK path/name, extraction provenance, complete archive size/SHA-256, and entry/payload hashes.

The current parser is a structural starting point only. After the matching rig arrives, the unit-to-bone mapping must be decoded, tested, and validated with an actual clip-driven face pose before GLB export.

## Change boundary

This phase changes only documentation and a machine-readable gate report. It does not modify the rig candidate, model/skin data, production GLB, Android assets, APK payload, roster, or XSave. No restricted source audit was repeated; `main` remains untouched.
