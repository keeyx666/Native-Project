# KeeyX Internationalization — Phase 11 audit

## Scope
This phase audits Java string literals across the native Android source before moving remaining user-facing text into Android resources. It deliberately does not bulk-replace literals: many strings are storage keys, JSON fields, Android intent actions, notification command IDs, file-format markers, regular expressions, or save-schema identifiers. Translating those would break compatibility.

## Findings
- `MainActivity.java` contains the largest remaining set of string literals. It includes visible labels, dialog text, status messages, internal preference keys, module identifiers, and routing labels. These need classification before migration.
- Repository classes contain user-visible validation/error messages alongside immutable save-format table names, JSON keys, and field identifiers. Only the former belong in `strings.xml`.
- `MusicPlaybackService.java` primarily contains Android action names and preference/channel identifiers; these must remain stable. Notification-facing text should use localized resources.
- `SaveFileCodec.java` contains file-format identifiers and validation errors. The file-format identifiers must remain unchanged; only messages surfaced to users should be localized.

## Next safe migration order
1. MainActivity: visible home/dashboard labels and module descriptions.
2. MainActivity: dialog titles, field hints, validation and Toast messages.
3. Repository errors: localize only messages displayed to users; preserve schema keys and identifiers.
4. Music service: localize notification title/content/actions while preserving action constants.
5. Add automated checks for resource-key parity and placeholder parity across the 9 currently bundled locale folders.

## Important limits
- The 9 bundled resource folders are `values`, `values-id`, `values-es`, `values-fr`, `values-de`, `values-pt`, `values-ja`, `values-ar`, and `values-zh-rCN`.
- A locale selector or resource folder does not prove complete translation coverage.
- This audit does not claim all countries or languages are translated.
- No APK build or device regression test was performed in this phase.
