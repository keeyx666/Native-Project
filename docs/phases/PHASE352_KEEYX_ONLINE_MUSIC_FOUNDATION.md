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
| 10 | Savoir Adore | Dreamers |

The remembered phrase “Savoir Adore” is the artist name; the agreed track title is “Dreamers”.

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

- [ ] Trace every Audius/provider reference in all active branches and backend code.
- [ ] Trace all online/local source selection and queue transitions.
- [ ] Trace Non-VIP/VIP UI gating and server-side entitlement checks.
- [ ] Trace equalizer attachment and audio-focus behavior during online playback.
- [ ] Trace YouTube UI, WebView lifecycle, static references, and shutdown call sites.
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

## 9. Exit criteria

PHASE352 foundation is complete only when the catalog source and rights gate are documented, the exact ten-track metadata is confirmed, the Audius/YouTube removal scope is fully mapped, and implementation tasks are split into testable Android/backend changes. This document alone does not claim a working streaming service.
