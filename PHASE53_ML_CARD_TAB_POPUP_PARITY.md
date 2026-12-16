# Phase 53 — Master League card, tab and popup surface parity

## Scope
Native-only styling pass based on `source-reference/index.html` CSS tokens and component geometry.

## Changes
- Added reusable native card surface matching `.card`: active `--card`/panel surface, `--line` border, 14dp corners.
- Added reusable native stat surface matching `.stat`: `--bg2` surface, `--line` border, 12dp corners.
- Status chips now use pill geometry matching compact `.chip`/status treatments.
- Selected side navigation uses a softer active-accent fill and 12dp rounded shape rather than the old sharp 3dp treatment.
- Portrait top navigation selected state now uses pill geometry, consistent with the index chip/tab language.
- All colors continue to resolve from active `KxUi` theme; click listeners and navigation targets are unchanged.

## Validation
- Source edits applied to `KxMasterLeague.java`.
- ZIP CRC validation performed after packaging.
- Android Gradle build/device rendering not run; this phase does not claim full UI parity.
