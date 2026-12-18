# Phase 228 — Master League navigation cleanup

## Scope
Small UI cleanup on `feature/ml-index-ui` while continuing the native Master League parity pass.

## Change
- Removed the redundant `Menu` entry from `KxMasterLeague.MENU`.
- Kept `Beranda` as the single home destination. The old `Menu` and `Beranda` entries both routed to the same home screen, which produced duplicate destinations in the portrait pill menu and landscape side menu.
- All other Master League destinations and their order remain unchanged.

## Preserved behavior
- No save schema or `.Xsave` data changes.
- No player, squad, club, league, transfer, finance, or contract repository changes.
- No change to theme token mapping through `KxMasterLeague.applyTheme(KxUi)`.
- No change to screen routing for the remaining menu entries.

## Validation
- Source-level check: the duplicate home entry was removed and `Beranda` remains the home route.
- Android Gradle build and device rendering were not run in this environment. This change must not be described as a completed UI parity or release validation.

## Next UI audit
Continue screen-by-screen against `source-reference/index.html` and the supplied Master League reference package. Verify portrait and landscape layouts, theme refresh, touch targets, text clipping, popup/sub-tab behavior, and every visible action before closing the parity checklist.
