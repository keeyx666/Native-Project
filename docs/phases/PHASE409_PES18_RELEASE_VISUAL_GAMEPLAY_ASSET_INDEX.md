# PHASE409 — PES2018 release visual/gameplay asset integration index

Date: 2026-12-26  
Branch: `KeeyX-Final`  
Source release: `leeyx-body-v11`

## Scope

The live Release contains 50 attachments and 10,696,015,728 bytes. The verified app downloader exposes 40 selected source assets. User save files, console executables, original game APK, reference model archive and gameplay reference video stay outside automatic installation.

## Current match scene

`FilamentMatchSceneView` loads `app/src/main/assets/match/keeyx_native_match.glb` as its fixed scene. Existing tests cover a pitch, mowing stripes, pitch markings, stands and goals; these remain synthetic blockout geometry, not converted retail PES2018 stadium assets.

## Source groups

- Stadium/pitch: `GRAFICOS.cpk`, `GRAMADOS.zip`, `PATCH.TURF_PITCH_RUMPUT.zip`.
- Scoreboard: `SCOREBOARD.PES2018.PORT.zip`.
- Master League presentation: `ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip`, `COACH-MANAGER.MASTERLEAGUE.zip`.
- Gameplay patch sources: `MINI.PATCH.PES18.V1.zip`, `pes18_elitevippatch_upd2627_callname.1.zip`.
- Other groups cover player/body/face/kit, audio/commentary, language and core CPK data.

## Missing historical Body Global archive

`New.Body.Global.Model.v11.zip` is no longer attached to any current repository Release; its former asset id also returns 404. The generic registry no longer advertises the dead URL. The dedicated Body downloader still accepts a previously verified local archive, but gives an explicit unavailability error before attempting a dead remote link.

## Runtime gates

Release archives remain source inputs, not runtime content. Stadium/scoreboard integration requires ZIP and nested CPK inventory, bounded extraction, WESYS/FMDL/texture decoding, conversion to renderable scene assets and scene regression tests. Gameplay patch archives require source mapping and data-compatibility checks before patch records are merged into KeeyX simulation logic.

Do not replace the match GLB blockout with unvalidated geometry. Face playback remains blocked until skinning validation passes. No UI changes or APK build are included.

## Audit workflow

`.github/workflows/pes18-release-stadium-gameplay-audit.yml` performs bounded ZIP central-directory and nested CPK inventories for turf, scoreboard, conference-room, coach and gameplay patch archives; it also verifies and inventories `GRAFICOS.cpk`. Reports are retained as an Actions artifact; original Release archives remain untouched.


## PHASE409 follow-up — stadium source identification

The first visual/gameplay audit confirms that:
- `GRAFICOS.cpk` is primarily stadium/pitch visual configuration and textures; it has the `common/bg/model/bg/stadium/` and `common/bg/model/bg/pitch/` namespaces.
- The turf patch has nine separate `ONFIRE06.cpk` variants. They are alternatives, not a merge set; Version 1 is inventoried independently as a neutral candidate.
- `SCOREBOARD.PES2018.PORT.zip` has multiple score/TV overlays. The exact `THEME PES OLD (4)/Oficial Pes 18/ONFIRE15.cpk` is inspected as the PES2018 baseline rather than arbitrarily selecting a newer theme.
- `GRAMADOS.zip` has one extensionless member. The follow-up workflow checks its actual file signature before assigning a format.
- `dt30_x36.cpk` is now classified as the stadium/field CPK source; `dt10_x36.cpk` is included for stadium database mapping.
- The MINI patch's non-`.cpk` STFS wrapper members are scanned individually, including `PATCH/nicho_stadium`, so stadium content is not overlooked just because the ZIP member suffix lacks `.cpk`.

The follow-up extracts only size/hash-verified raw path candidates from dt30 within explicit per-file, total-byte and file-count limits; WESYS decoding is separate and bounded. No candidate geometry is activated in the match scene until FMDL decode, GLB export, material checks and Filament scene regression pass.


## Audit reuse and targeted follow-up

The completed broad nested-CPK census from the earlier stadium/gameplay audit is retained as the baseline report. This follow-up workflow reuses that evidence and spends its scan budget on the uninspected stadium CPK (`dt30_x36.cpk`), the stadium database (`dt10_x36.cpk`), the GRAMADOS wrapper signature, a single neutral turf CPK, the PES2018 baseline scoreboard package, and the explicitly selected MINI patch STFS members including `PATCH/nicho_stadium`.


## PHASE409 follow-up — corrected WESYS and path selection

A direct PES18 `.model` header sample showed the WESYS size words in little-endian order. The decoder now identifies either little- or big-endian fields only when the compressed-size word matches the exact physical payload length; the cumulative decode budget uses that detected byte order too. The dt30 extraction filter is now restricted to `common/bg/model/bg/stadium/`, `pitch/`, and `goal/`, preventing `st001` tokens in audio/cheer paths from consuming the extraction budget. Decoded stadium models receive bounded header/boundary/payload and generic structural probes, but none is promoted to GLB/runtime until geometry layout is independently understood. `dt10` stadium database records are separately extracted under hash/offset/size limits.


## PHASE409 follow-up — static MODEL v19 diagnostic GLB

A bounded exporter now emits one static GLB per matching unskinned MODEL v19 source file from the st001 stand, pitch and goal directories. Every export re-runs the structural parser with vertex buffers enabled, rejects any bone/weight/index skin streams, checks finite positions/normals/UVs and index bounds, and validates the GLB 2.0 JSON/BIN container after writing. Reports include vertex/triangle counts, bounds, source path and material status. The neutral PBR material is diagnostic only; original LightMapG3 and material-pointer semantics remain open. These GLBs are never installed as production match-scene assets.
