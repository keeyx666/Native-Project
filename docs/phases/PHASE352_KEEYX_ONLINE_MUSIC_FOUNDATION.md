# PHASE352 — KeeyX Online Music Foundation

Status: foundation specification / audit checkpoint  
Target branch: `integration/phase352-keeyx-online-music-foundation`  
Base: current `main`  
Scope: replace the Audius-facing online music experience with a first-party KeeyX Online catalog while preserving native local playback.

## 1. Goals and non-goals

### Goals
- Brand the online catalog and entry point as **KeeyX Online**; remove Audius-specific product wording and provider coupling.
- Keep the local-device music picker and local playback path independent from online catalog playback.
- Preserve the native Android Java UI and existing playback service, volume policy, equalizer, and cassette/vinyl presentation.
- Provide a stable catalog contract that can later be backed by a KeeyX-controlled API and storage/CDN.
- Enforce catalog availability and track playback authorization on the server; never trust client-supplied VIP status.
- Preserve the agreed ten-track starter catalog and tier behavior below.

### Non-goals for this foundation
- No audio files are copied into this repository.
- No unlicensed audio is hosted, proxied, or redistributed.
- No public streaming endpoint is enabled until ownership/licensing, permitted territories, and streaming rights for each recording are documented.
- No changes to `main`, no PR merge, and no unrelated branch consolidation.

## 2. Starter catalog (10 tracks)

The previously agreed starter list is recorded here. Track names are metadata only; this document does not assert that KeeyX has streaming or redistribution rights.

| # | Artist | Track |
|---:|---|---|
| 1 | Avenged Sevenfold | So Far Away |
| 2 | Bring Me The Horizon | Drown |
| 3 | Glass Animals | Heat Waves |
| 4 | Harry Styles | As It Was |
| 5 | Lana Del Rey | Summertime Sadness |
| 6 | Linkin Park | In the End |
| 7 | My Chemical Romance | Helena |
| 8 | Ricky Montgomery | Line Without a Hook |
| 9 | Saosin | You're Not Alone |
| 10 | Not confirmed | Savoir Adore (exact artist/title split still needs confirmation) |

The user recalled the phrase “Savoir Adore”. The available prior context confirms the other seven artist/title pairs, but does not establish whether “Savoir Adore” is the artist or exact track title; do not silently turn it into “Dreamers” without confirmation.

## 3. Agreed product behavior

### Non-VIP
- Automatically plays the ten-track starter sequence.
- No playlist UI, track-selection buttons, music panel, or floating overlay.
- The catalog is limited to the ten approved starter entries.
- The client must not expose VIP-only playlist mutation or personal-track-add controls.

### VIP
- Can open the playlist and use playback controls.
- Can use the equalizer.
- Can add personal/local songs to their own playlist.
- Personal/local additions remain distinct from the KeeyX Online server catalog unless separately licensed and uploaded through an approved workflow.

These are product requirements, not proof that the current `main` implementation already enforces them. Existing implementation must be inspected before changing UI visibility or entitlement checks.

## 4. Proposed service contract (to be implemented only after rights and backend audit)

- `GET /api/music/catalog`: return published catalog metadata, catalog version, and pagination/cursor information.
- `GET /api/music/tracks/:trackId/stream`: authorize the account and return a short-lived playback URL or stream response.
- `GET /api/music/me/entitlement`: return server-derived music tier and permitted capabilities.
- `POST /api/music/playback-events`: optional minimal telemetry, only if required and privacy-reviewed.

Server rules:
- Authenticate account tokens using the existing account session mechanism.
- Derive VIP entitlement from authoritative server state; never accept a client boolean such as `isVip=true`.
- Validate publication status, territory, license window, and playback limits before issuing a stream URL.
- Use short-lived signed URLs, private object storage, rate limits, and auditable access logs.
- Do not return storage credentials, signing secrets, or permanent private object URLs to the app.
- Do not add offline downloads or redistribution unless the relevant rights explicitly permit them.

Suggested catalog metadata fields:
`id`, `artist`, `title`, `durationMs`, `artworkUrl`, `streamAvailability`, `territories`, `licenseStartsAt`, `licenseEndsAt`, `catalogVersion`.

## 5. Native Android integration constraints

- Keep `MusicPlaybackService` as the playback owner unless source audit proves a necessary, narrowly scoped change.
- Keep local SAF/device playback working when the online catalog is unavailable.
- Route online playback through a distinct source abstraction; do not overload local file URIs or mix local queue entries with server track IDs.
- Preserve current volume slider state, mute behavior, audio-focus handling, transient ducking, and equalizer attachment.
- Preserve the existing two-second track gap for automatic transitions if still present in current `main`; explicit Next/Previous remains immediate if that is current behavior.
- Do not reintroduce a per-track fade that causes volume pumping.
- Online errors must not corrupt or clear the local playlist/queue.
- YouTube feature removal is a separate explicit cleanup item: remove its UI entry points, WebView state/lifecycle, and all call sites, then verify no YouTube references remain in active source. Do not remove unrelated WebView/assets without auditing their use.

## 6. Rights and release gate

Before enabling any online stream, record for every track:
- recording/master rights holder and evidence of permission;
- composition/publishing rights or a valid license covering the intended use;
- permitted streaming use, territories, term, and monetization conditions;
- artwork rights and attribution requirements;
- takedown/contact process.

A public API or user-provided link is not evidence of permission to host or re-stream a recording. Until this gate is satisfied, catalog entries may exist as metadata for development/testing only and stream requests must remain disabled.

## 7. Audit checklist before implementation

- [x] Trace Audius references in the current `main` music implementation and tests; a full all-branch historical scan remains open.
- [x] Trace current online/local source acceptance and queue handling in `MusicPlaybackService` and `MusicNow`.
- [x] Trace current Non-VIP/VIP service gate; found a mismatch with the desired Non-VIP online soundtrack behavior.
- [x] Trace YouTube UI, WebView lifecycle, and shutdown call site in current `main`.
- [ ] Trace equalizer attachment and audio-focus behavior specifically for a future KeeyX Online source.
- [ ] Locate the original approved 10-track decision in repository history/docs and compare it with this recovered list.
- [ ] Verify rights evidence for all ten recordings before streaming is enabled.
- [ ] Add backend contract tests and Android tests before enabling the service.
- [ ] Run native unit tests, debug APK compile, backend tests, and device playback checks; report each result separately.

## 8. Known baseline findings (from the current audit)

- `KxMusicOverlay` on `main` still contains YouTube WebView methods and UI flow; YouTube has not yet been removed.
- `KxMusicBubble` calls `KxMusicOverlay.stopYoutubeAll()`; this call site must be handled in a coordinated cleanup.
- `MusicPlaybackService` on `main` uses native `MediaPlayer`, foreground playback, audio focus, volume policy, and temporary ducking. Preserve these behaviors.
- No confirmed Audius API/backend route or KeeyX Online streaming backend was found in the inspected server/package search. This is an audit finding, not proof no such reference exists elsewhere.
- PHASE351 native equalizer PR CI run 50631037215 completed successfully for JVM unit tests, debug APK compilation, and cloud `.Xsave` backend validation. No artifact was uploaded by that run, and no physical-device playback test was performed.

## 8.1 Detailed source audit — current `main`

Inspected source files and blob SHAs:
- `AudiusApi.java` — `e78081d24d8bbd64d8d8c769ac2762d256599880`
- `AudiusApiTest.java` — `00eb8212801ce5ed2b9af4c7ae80eee022d8fec7`
- `MusicPlaybackService.java` — `861e625681230c2c638eae781c0a7a14f62db2b7`
- `MusicNow.java` — `6d62405a4f1ae199b7913fd561b29d80dabb7f90`
- `KxMusicOverlay.java` — `61e7b91b98d0d4ab40cba3087ee6c4dc07e55068`
- `KxMusicBubble.java` — `83f6831bb9c43ac0b6aca5157b5c042186454fbb`
- `KxMusicPanelActivity.java` — `1ae195e177a9871603805e7936a547bbfb6bd987`
- `backend/src/server.js` — `d34d1c6ba97895cc0d7898ae5e46e047c6bf70eb`
- `backend/package.json` — `cfbd0c485cc786f6f749993eddbe168dcbd91dfe`

### Audius coupling
- `AudiusApi.java` hardcodes `https://api.audius.co/v1`, builds trending/search URLs, builds track stream URLs, parses Audius JSON, and allowlists `audius.co` HTTPS hosts.
- `MusicPlaybackService.hasReadableAccess()` accepts HTTPS only when `AudiusApi.isAllowedHost()` passes. It strips the URI fragment before giving the stream URL to `MediaPlayer`.
- `MusicPlaybackService.resolveName()` uses Audius fragment metadata for HTTPS queue entries.
- `MusicNow.resolveMetadata()` reads title/artist/artwork from Audius URI fragments; local SAF/file metadata is handled separately through `MediaMetadataRetriever`.
- `AudiusApiTest.java` has tests for Audius URLs, queue metadata, host allowlisting, and JSON parsing.
- The inspected `KxMusicOverlay` contains no call to Audius trending/search; its visible playlist is the persisted playback queue and local file picker. `AudiusApi` has no discovered active UI call site in the inspected music overlay. Therefore the helper and queue support exist, but a complete Audius browse/search screen was not found in the inspected active overlay.
- No Audius route or dependency was found in the inspected backend server/package files. Current implementation is provider-direct from the Android client, not a KeeyX backend catalog.

### YouTube coupling and separate local video support
- `KxMusicOverlay` adds `ytBox()` to the full panel and contains `askYoutube()`, YouTube URL parsing, static `ytKeep` WebView/context state, embed/search navigation, attach/detach/destroy lifecycle, and `stopYoutubeAll()`.
- In the inspected current `main` file, `askYoutube()` has no call site and `ytBtn` is declared but unused. The YouTube code appears unreachable from the visible UI at this baseline, although the hidden YouTube container is still added to the panel.
- `KxMusicBubble.shutdownAll()` calls `KxMusicOverlay.stopYoutubeAll()`.
- The panel's `close()` detaches the WebView rather than destroying it, so an already-open YouTube instance can continue while the panel is closed.
- Separately, `MusicPlaybackService` supports a video surface and `KxMusicOverlay.videoBox()` displays video from a locally selected media file. This is not the YouTube WebView. Do not remove this local video capability merely because YouTube is removed unless product scope explicitly says so.
- `KxMusicPanelActivity` uses SAF and accepts `audio/*` and `video/*`.

### Critical VIP/non-VIP mismatch
- `MusicPlaybackService.onStartCommand()` rejects every action for a non-VIP account except `ACTION_STOP`, releases the player, and stops the service.
- A periodic `vipExpiryCheck` also stops playback once `VipStatus.active()` is false.
- This conflicts with the PHASE352 product requirement that Non-VIP automatically plays the ten-track KeeyX Online sequence. The comment in `onCreate()` saying Non-VIP soundtrack uses `MediaPlayer` does not override the actual guard.
- This must be redesigned deliberately: allow only the tightly scoped, server-authorized ten-track starter mode for Non-VIP; keep playlist editing, manual track selection, equalizer and personal/local playlist features VIP-only according to the agreed product rules. Never rely on hiding buttons as authorization.

### Equalizer candidate audit — PHASE351 branch
- `MusicEqualizer` attaches Android `Equalizer` and `BassBoost` effects to the active `MediaPlayer` audio session, and releases both on player release.
- `MusicPlaybackService` creates the effects in `onPrepared()` and applies saved settings; `KxMusicOverlay` exposes five-band presets and Bass Boost controls.
- This is an Android-device effect layer, so actual supported bands/ranges and BassBoost capability depend on the device audio implementation. CI compilation does not prove audible output or stability on every device.
- PHASE351's successful CI run covers JVM tests, debug APK compilation, and backend `.Xsave` validation only; no device audio/equalizer test is recorded.

### Local playback and audio behavior to preserve
- Native `MediaPlayer` owns queue playback, with persisted URI/name queue and SAF permissions.
- Local SAF/file paths and Audius HTTPS paths currently share the same URI queue; KeeyX Online should introduce an explicit source/track model so server track IDs and local content URIs cannot be confused.
- Existing implementation has a 2-second automatic track transition delay, immediate manual Next/Previous, persisted volume/mute, audio-focus ducking, and equalizer integration in the PHASE351 candidate. Preserve and regression-test these.
- LRCLIB is used only for lyrics lookup in `MusicNow`; it is not the streaming provider. Keep lyrics lookup separable from the catalog/stream backend.

### Backend integration fit
- The existing backend uses a Node HTTP route dispatcher under `/v1/...`, not Express `app.get()`/`app.post()` routes.
- Existing account authentication is `authenticatedAccount(req)`, which validates a bearer access token against hashed, non-revoked, unexpired sessions.
- Existing VIP entitlement is exposed through `/v1/me/entitlement`; a future music route should use the same authoritative account/session and entitlement source rather than trusting Android local `VipStatus` alone.
- The current server route table has no `/v1/music/...` endpoint. No music catalog/stream tables or music-specific package dependency were found in the inspected `server.js` and `package.json`.
- Therefore the proposed endpoint names in Section 4 should be adapted to the repository's `/v1/music/...` convention when implementation begins; they are not existing APIs.

### Rights and catalog warning
- The current Audius client can discover and stream provider tracks, but that does not grant KeeyX rights to copy, proxy, host, or re-stream those recordings.
- KeeyX Online should only stream recordings for which the required rights are documented, or use a service whose license expressly permits this product's intended use. Until then, keep stream endpoints disabled.


## 9. Exit criteria

PHASE352 foundation is complete only when the catalog source and rights gate are documented, the exact ten-track metadata is confirmed, the Audius/YouTube removal scope is fully mapped, and implementation tasks are split into testable Android/backend changes. This document alone does not claim a working streaming service.
