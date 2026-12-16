# Phase 172 — Floating Music Visual Polish

## Changes
- Refined the in-app floating music popup with a theme-aware maroon gradient panel, rounded border, spacing, and a compact header.
- Added a native rotating vinyl-style KeeyX disc indicator while playback state is `Playing`; the animation stops when paused/stopped or when the popup closes.
- Improved title truncation and playlist status presentation.
- Replaced the generic mode label with the active mode name (Normal / Acak lagu / Ulang playlist).
- Kept Previous, Play/Pause, Next, Stop, mode selection, and volume routed through the existing `MusicPlaybackService` APIs.
- Kept the control inside the app window; no overlay permission was added.

## Validation
- Source-level checks verified the existing service actions remain wired and the popup animation is lifecycle-stopped on dismissal.
- ZIP integrity checked after packaging.
- Android Gradle build and on-device visual/animation checks were not run in this environment.

## Scope note
This phase does not invent or substitute real club crests. Club logo rendering requires the active club identity and matching logo asset mapping; the disc is branded KeeyX instead.
