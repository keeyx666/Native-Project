# KeeyX Native bilingual UI audit — Phase 17

Date: 24 December 2026
Branch: KeeyX-Claude

## Scope reviewed

Reviewed the shared UI and the principal native screens: GameShell navigation, world selector, Home/Welcome, X Legacy entry and career surfaces, X League, X Majesty, Players, Database/Data Pack, Mod & Assets, Tactics, Settings, Music Player/overlay, splash copy, common dialogs, and toast notifications.

## Findings and changes

- The app's current language selector offers id and en only. The previous documentation incorrectly implied Android system-locale discovery and nine selectable languages; the active policy and settings copy are now aligned with the actual two-language selector.
- Added 343 exact Indonesian-to-English dictionary entries for repeated navigation labels, world pages, online competition, player management, Data Pack, settings, and music controls.
- Added narrowly scoped dynamic translations for music button size and visible-area percentages.
- Centralized translation at KxDialog for fixed titles, messages, action buttons, and item lists. This closes direct-literal dialog gaps in Cloud conflict/recovery/history and music settings.
- Centralized fixed-string toast translation in KxToast and routed GameScreens Cloud/status toasts through it.
- Updated direct music-overlay labels that change after slider interaction or playback-state changes so they are translated after the initial render too.
- Added regression tests for common English labels, music dialog copy, slider templates, Indonesian preservation, and the supported language selector.
- Updated app language descriptions and the internationalization docs to state the supported id/en pair and the Indonesian fallback for unsupported tags.

## Deliberately not translated

Player and club names, track titles and artists, save-file names/content, JSON/schema fields, preference keys, action IDs, file-format markers, and exception details that may contain user data are left unchanged.

## Remaining audit boundaries

- This is not yet a claim that every source literal in the 500KB+ GameScreens, MainActivity, and music overlay code has a reviewed English counterpart.
- A source-level sweep still finds fixed strings outside the text-helper patterns, especially accessibility descriptions, a few Android framework prompts, and notification/service surfaces.
- Repository-originated error details and user-entered values need case-by-case decisions; translating them indiscriminately could corrupt names or diagnostics.
- Emulator/device review is still required for English text expansion, portrait/landscape clipping, TalkBack descriptions, and live switching while a dialog or overlay is open.

## Validation target

Native unit tests and the debug APK build must pass on this commit. A successful build does not substitute for visual checks on physical portrait and landscape devices.
