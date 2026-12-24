# KeeyX Native Internationalization

## Supported application languages

The native application currently offers **Bahasa Indonesia (id)** and **English (en)** in its in-app language selector. Indonesian is the default. The selector does not currently follow the Android system language automatically; choosing a language is an explicit app preference and the Activity is recreated to apply it.

KeeyXLocale accepts BCP-47 tags for compatibility, normalizes Indonesian legacy tag in to id, accepts English variants such as en-US, and safely falls back to Indonesian for unsupported tags. The repository contains additional historical Android resource bundles, but they are **not exposed as supported app languages** in the current selector and should not be advertised as complete translations.

## How UI language is applied

- Native screen text helpers (KxUi.text, single, caps, buttons, and the world selector) resolve fixed Indonesian UI labels through Lang.t.
- KxDialog translates fixed dialog titles, messages, buttons, and item lists, including callers that provide direct Indonesian literals.
- KxToast translates fixed string notifications while preserving dynamic data, such as player names, club names, track titles, file names, and exception details.
- Canonical branding remains unchanged: **Three Worlds, One Universe** and **Your Football, Your Control.**
- Unsupported or unreviewed text falls back to the supplied Indonesian source string. That fallback is intentional and must be reported as a coverage gap, not treated as a translated English string.

## Audit and quality gates

1. Keep preference keys, JSON/schema keys, file-format markers, action IDs, player names, club names, song metadata, and save contents out of the translation map.
2. Add exact dictionary entries for fixed UI phrases. Use narrow regex patterns only for stable, well-defined dynamic templates such as progress counters or slider values.
3. Keep Indonesian untouched and verify English translations through LangTest.
4. Keep string-resource placeholders identical between values and values-id.
5. Build the Android app and run native unit tests after localization changes. Device-level portrait, landscape, and live language-switch checks remain necessary before claiming full translation coverage.

## Current limits

- The selector currently exposes two languages only: Indonesian and English.
- Not every hard-coded string in the full native codebase has been extracted or reviewed.
- Some repository-originated error details and user-provided data intentionally remain unchanged.
- Additional bundled locale resource folders are legacy/partial bundles; their presence alone is not proof of supported language coverage.
- Accessibility descriptions and every notification/service message still require a separate complete pass.

## 24 December 2026 UI audit

See INTERNATIONALIZATION_PHASE17_UI_AUDIT.md for the current bilingual audit, the common dialog/toast fixes, tested screen labels, and outstanding coverage boundaries.
