# KeeyX Native Migration Status — 14 December 2026

## Current build target
- Android package ID: `com.x.keeyx2`
- App label: `KeeyX`
- Minimum Android: API 26 (Android 8)
- Build: GitHub Actions workflow `Build KeeyX Native APK` (`.github/workflows/build-native.yml`)

## Implemented native foundation
- Android Java `Activity` launcher and native Android Views.
- `.imlsave` import/export through Android Storage Access Framework and `SaveFileCodec`.
- Native save repositories for player data, squad, club/league, finance, transfer and contract data.
- Basic native player list/editor and native finance/transfer read screens.
- Native theme data/manager.
- Native music service using Android `MediaPlayer`, persistent URI permissions, playlist queue, previous/next, notification controls, background playback, audio focus and saved volume. Volume changes are now applied to the active player as well as persisted.

## Not yet complete / not certified
- Full parity with the original KeeyX application is not achieved.
- The current native music screen is a basic control surface; floating cassette popup, shuffle/repeat, sleep timer, online Audius integration, and full legacy music settings are not yet ported.
- Full player editor, transfer commits, contract editing, complete club/league/schedule/table screens, full theme/language parity and all original interactions remain incomplete.
- The legacy HTML/JavaScript is retained under `baseline/legacy-hybrid` for reference only; it is not included in the Android source set.
- No local Android build or device runtime test is claimed. The environment used for this handoff has no configured Android SDK/Gradle installation. GitHub Actions must perform the first compile check.

## Release gate
Do not label this package a complete full-native replacement until GitHub Actions build succeeds and the APK passes device regression tests for import/export, player editing, squad, clubs, finance, transfers, music, background playback, volume, navigation and theme behavior.
