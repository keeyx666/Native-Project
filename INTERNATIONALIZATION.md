# KeeyX Global Internationalization

## Locale model
KeeyX stores app language preferences as BCP-47 tags (for example `id`, `en-US`, `pt-BR`, `zh-Hans`, or `ar`). An empty preference means **System default**. Locale selection uses the locale inventory exposed by the Android runtime on the device, and the selector is searchable by English name, native name, region, and tag.

## Important distinction: countries, locales, and translations
- A country is not the same thing as a language. Many countries use multiple languages, and many languages are used across multiple countries.
- Android's locale inventory varies by OS version and device. It is not a promise that every country's official language or every regional variant is present on every device.
- Selecting a locale applies Android locale formatting and layout direction. It does **not** automatically translate hard-coded KeeyX text.
- A locale is considered translated only after its app strings have a reviewed translation resource. Missing resources must use a clearly defined fallback; do not claim full translation coverage from locale selection alone.

## Translation completion workflow
1. Extract every user-visible string from native Java, XML, notifications, dialogs, and service UI into Android string resources.
2. Establish Indonesian (`values`) and English (`values-en`) as the reviewed source/fallback pair.
3. Add reviewed locale resource directories using Android's BCP-47 resource qualifier conventions (for example `values-pt-rBR`, `values-zh-rCN`, and `values-ar`).
4. Validate placeholder parity, plural forms, text expansion, font glyph coverage, and RTL layouts.
5. Test each locale on an emulator/device configured for that language and verify that no screen silently mixes languages.
6. Publish a coverage report listing translated, partially translated, and fallback-only locales. Never label fallback-only locales as complete.

## Current implementation status
- [x] Persist app locale tag.
- [x] Follow system default when no app locale is selected.
- [x] Enumerate runtime-provided locales and regional variants.
- [x] Search locale list by English/native names and BCP-47 tag.
- [x] Apply locale and RTL layout direction to the Activity context.
- [ ] Move all native hard-coded strings into resources.
- [ ] Complete reviewed translation bundles for every declared supported language.
- [ ] Run locale-by-locale UI, formatting, accessibility, and RTL regression tests.

This package is an internationalization foundation, not a claim of complete translations for every country or language.

## Phase 4 — core native screen labels

- Added fixed-label localization for the Dashboard/Save Manager entry points, player list, squad and formation controls, and related action buttons.
- Added Indonesian, English, Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese labels.
- The helper only translates exact fixed UI labels. Player names, save contents, numeric values, and other dynamic user data are deliberately left unchanged.
- This phase does not claim complete translation of every toast, dialog, repository message, or screen. Those still require extraction into Android string resources and review.


## Phase 5 — native interaction messages

The main native activity now routes common fixed interaction text through the existing locale lookup for Indonesian, English, Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese. Covered messages include save import/export, audio selection/loading, player and squad actions, formation dialogs, and common module read/save errors. Dynamic exception details and user-provided/player/save data are intentionally left unchanged.

**Coverage remains partial.** Service notifications, every screen, accessibility descriptions, plurals, and all locale variants have not yet been fully translated or verified. A successful Android build and device regression pass are still required.
