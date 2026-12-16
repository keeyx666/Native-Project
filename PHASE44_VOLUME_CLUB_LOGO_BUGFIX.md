# KeeyX Phase 44 — Volume Overlay & Active Club Crest Sync

## Scope
Bug fixes only. The UI reference remains `source-reference/index.html`; no redesign, new features, save schema changes, or theme changes were made.

## Fixes
- `GameShell.bindMyCrest()` now refreshes `ClubCrests.activeClub` and `activeName` from the currently loaded career save whenever the active crest is bound.
- The volume overlay now synchronizes its `logo_src=club` image to the active career club instead of retaining a stale previously selected club image.
- Club logo fetching remains asynchronous. A result is discarded if the active club changed while the fetch was in progress.
- `logo_club` and `logo_ts` are updated after a successful image save; the existing SharedPreferences listener then refreshes the running overlay.
- The user's separate volume-button size (`size`) and visible-edge percentage (`show`) settings are preserved. No values are overwritten.
- Manual image and album logo modes are preserved; automatic active-club synchronization only runs in club mode.

## Validation
- Source-level diff reviewed.
- ZIP integrity tested after packaging.
- Android Gradle build/device test not run: this project directory has no `gradlew` or Gradle wrapper JAR in the available environment.
