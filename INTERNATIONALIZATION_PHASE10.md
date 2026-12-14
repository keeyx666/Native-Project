# KeeyX Internationalization — Phase 10

## Scope
Migrated another batch of fixed, user-facing labels and explanatory copy in `MainActivity` to Android string resources. Added finance, transfer, contract, club/league, squad/theme headings, read-only explanations, and coordinate/formational labels. `uiLabel()` now resolves these strings through the active Android locale.

## Locale bundles
Updated the existing 9 resource sets: default English, Indonesian, Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese. Placeholder-bearing strings retain Android format placeholders such as `%1$d` and `%2$s`.

## Safety of data
Dynamic player names, club names, save contents, audio filenames, IDs, and stored game data are intentionally not translated or rewritten. No repository, save codec, transfer, finance, or playback logic was modified.

## Validation
- Parsed all 9 `strings.xml` files as XML.
- Verified the same set of string resource names exists in every locale.
- Checked for duplicate names and placeholder signature mismatches.
- ZIP integrity checked after packaging.

## Limitations
This is a partial UI translation pass, not full country/language coverage. Other hardcoded strings and non-MainActivity screens may remain. Android compilation and device regression testing were not performed in this environment.
