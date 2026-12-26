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
