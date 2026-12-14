# KeeyX Native Migration Status — 14 December 2026

## Current build target
- Android package ID: `com.x.keeyx2`
- App label: `KeeyX`
- Minimum Android: API 26 (Android 8)
- Build: GitHub Actions workflow `Build KeeyX Native APK` (`.github/workflows/build-native.yml`)

## Implemented native foundation
- Android Java `Activity` launcher and native Android Views.
- `.Xsave` import/export (with legacy `.imlsave` import compatibility) through Android Storage Access Framework and `SaveFileCodec`.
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

## 14 Dec 2026 — International language foundation
- Added `KeeyXLocale` using BCP-47 language tags, persistent app-language preference, device-default mode, and Android/ICU locale inventory.
- Added a language selector in Native Settings. It lists language/region variants available from the Android runtime and applies locale + RTL layout direction on Activity recreation.
- Important scope note: this is locale-selection infrastructure, not a claim that every hard-coded UI string has been translated. Full country/language coverage requires professionally reviewed translation resources for every target locale and a complete pass over all UI strings. Missing translations currently fall back to the existing app text; they are not silently machine-translated.

## 14 Dec 2026 — International locale selector update
- The language selector is now searchable by language name, native-language name, region, or BCP-47 tag.
- Locale entries display both English and native names, plus the exact language-region tag.
- The selector enumerates the locale inventory supplied by the Android runtime on the device. This is device/runtime locale coverage, not a guarantee that every country has a dedicated locale or that every displayed locale has a completed KeeyX translation.
- Selecting a locale persists the BCP-47 tag and recreates the Activity so Android formatting and RTL direction can be applied.
- Translation completeness remains a separate release task: native hard-coded strings must be moved to resources and reviewed translation bundles must be supplied for each supported language. Missing translations must remain explicit fallbacks rather than fabricated translations.

## Internationalization Phase 3 (14 Dec 2026)
- Settings and language-picker UI now use Android string resources.
- Resource translations added for Indonesian, English (default), Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese.
- Indonesian locale variants are prioritized at the top of the locale list.
- This is a partial UI translation, not yet full-app/global-language completion. Other screens still contain hard-coded strings and fall back to default resources.
- XML parsing and resource-key coverage checks passed. No Gradle wrapper is present, so APK compilation/device verification was not performed.

## 14 Dec 2026 — Internationalization Phase 4

Added a fixed-label localization layer to MainActivity for core Dashboard/Save Manager entry points, player list, squad/formation headings and action buttons. Labels are available in Indonesian, English, Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese. Dynamic save/player data is not translated. This is partial screen-label coverage only; toasts, many dialogs, and remaining module strings still need resource extraction and translation. No APK build or device regression test is claimed by this update.


## 14 Dec 2026 — International locale phase 5

- Added translated fixed interaction copy in the native main activity for the nine bundled language choices: Indonesian, English, Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese.
- Covered common save import/export feedback, audio selection/loading feedback, player and squad actions, formation dialogs, and module read/save errors.
- Applied the same translation lookup to relevant toast messages and dialog titles/actions while preserving dynamic error details and user/save data.
- This remains partial UI coverage. It does not certify every screen, service notification, accessibility label, or every runtime locale.
- Build and device regression tests are still required; no APK build is claimed for this phase.

## 14 Dec 2026 — `.Xsave` round-trip audit (Phase 14)
- Confirmed the supplied `.Xsave` fixture is GZIP containing `keeyx-career-save` with nested `career.sourceSave` (`73ml-save`).
- Reviewed the native codec path: repositories edit the nested source save; dirty export writes it back into the outer career envelope while retaining other career metadata.
- Added `tools_test_xsave.py` and `INTERNATIONALIZATION_PHASE14.md` for repeatable offline fixture validation.
- Structural fixture test passed (11 tables, 43,586 rows); this is not an Android device test or APK build.
