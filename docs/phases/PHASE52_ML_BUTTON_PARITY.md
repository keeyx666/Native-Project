# Phase 52 — Master League button parity

## Scope
Small native-only visual parity pass against `source-reference/index.html`.

## Changes
- Primary Master League buttons now use the active theme's `--ac2` token as a solid fill, matching `button.pri` / `.btn.pri`.
- Secondary buttons now use the active `--card` surface and `--line` border, matching the reference button surface hierarchy.
- Both button types use 10dp rounded corners, matching the reference's 10px button radius at the default density.
- Existing click listeners, labels, and screen flows are unchanged.

## Validation
- Source-level diff reviewed.
- ZIP CRC validation performed after packaging.
- Android Gradle build/device rendering not run in this environment; visual parity is not claimed complete.
