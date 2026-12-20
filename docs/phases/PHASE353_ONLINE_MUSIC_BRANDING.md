# PHASE353 — Online Music Branding (Audius Provider)

Status: implementation checkpoint  
Branch: `feature/online-music-branding-audius-provider`  
Base: `main`

## Decision
The user confirmed that Audius may remain the online music provider. In the KeeyX interface and user-facing fallback text, the feature is branded **Online**. Audius remains an internal provider implementation detail.

## Changes
- `MusicPlaybackService.resolveName()` now uses **Online** instead of **Audius** when an HTTPS queue item has no title metadata.
- `MusicNow` documentation describes the online source as Online (Audius).
- No endpoint, stream URL, parser, host allowlist, local playback, queue format, or audio behavior was changed.

## Important baseline limitation
The current inspected overlay does not contain a working Audius catalog/search screen. `AudiusApi` provides URL construction and parsing helpers, but no active Audius browse/search call was found in the inspected overlay. This change therefore updates branding only; it does not claim to add an Online catalog UI.

## Preserved
- Audius API integration and host validation.
- Native local SAF/file playback and local video playback.
- Existing playback service, queue behavior, volume, audio focus, and equalizer code.
- No changes to `main`; no existing PR was merged.

## Validation
Source edits are limited to a fallback label and a JavaDoc clarification. Build/tests have not been run in this environment.