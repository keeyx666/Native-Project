# Phase 3 — Native UI parity audit

Date: 19 December 2026  
Branch: `main`

## Reference inspected
- Current Library `index.html` (KeeyX Editor reference).
- Native `GameShell`, `GameScreens`, `KxMasterLeague`, `KxUi`, `KxPanels`, and music overlay source.

## Findings

### Home
- Native Home contains the club/league summary, standings and season statistics, quick actions, next-match card, online/career/Master League shortcuts, notifications, recent results, additional navigation, and save note.
- The reference Home's club-change workflow (`clubHTML()`) now has a native dashboard action backed by `NativeClubSwitchService`. It creates a backup first, validates the season boundary and destination schedule, and migrates roster/world/league references transactionally. Cross-competition coverage has been added to JVM tests; automated verification is still running.
- The summary-card crest watermark remains behind the card content and is VIP-gated, matching the reference `clubLogoHTML()` behavior.

### Header and Master League
- The shared native header keeps the active club crest in a fixed column beside KeeyX identity and action controls.
- Master League has its own club identity row and a fixed crest slot; landscape uses the side rail and portrait uses the bottom section dock.
- Master League screen inventory includes the club, squad, player, contract, awards, tactics, transfer, development, finance, coaching, season, standings, schedule, statistics, and Europe sections. Existing content and native action handlers were not changed in this pass.

### Transparency
- The native glass mode sets `FLAG_SHOW_WALLPAPER`, a transparent window background, and a semi-transparent page background.
- The glass control exposes both transparency and darkness sliders; the music panel also applies the selected transparency level.
- Wallpaper rendering and appearance still require a device visual check, especially on MIUI/Android 12.

### Music panel — corrected
- The reference `#muPanel` has a KeeyX Musik heading and player controls, but no large floating club watermark.
- Removed the VIP club-watermark overlay from the in-app music panel and the legacy fallback popup.
- The active club crest remains in its fixed header/identity column and the VIP watermark on the Home summary card remains unchanged.

## Changes in this phase
- `KxMusicOverlay`: removed the corner-crest layer from the music panel.
- `MainActivity`: legacy fallback music popup now uses the panel directly without a floating club-crest overlay.
- `CareerScreens` and `NativeClubSwitchService`: added the native club-switch flow with pre-operation backup and optional budget selection.
- `NativeCareerRepository`: added cache invalidation after save transactions.
- `NativeClubSwitchServiceTest`: added same-league, cross-competition, and mid-season rejection coverage.

## Validation
- Static source checks only: music overlay no longer calls `KxCornerLogo.layer()`; fallback popup no longer adds a `KxCornerLogo` layer; Home and Master League header crest slots remain.
- The first CI attempt exposed a Java source formatting error; it was fixed. The corrected branch has a new JVM test run in progress.
- No successful APK build, screenshot comparison, device glass/wallpaper validation, or on-device UI test is claimed.
- Full parity is not claimed until CI passes and the native UI is checked against the supplied reference videos on-device.
