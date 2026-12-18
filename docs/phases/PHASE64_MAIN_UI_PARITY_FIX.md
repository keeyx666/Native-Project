# Phase 64 — Main UI parity foundation fix

## Reference
`source-reference/index.html` is the single visual and interaction reference. The Android implementation remains native; the reference HTML is not shipped as a runtime UI.

## Changes in this phase
- Removed global snapping of spacing values. Odd dp values now remain exact instead of being rounded up.
- Removed global snapping of text sizes. Fractional sp values now remain exact, preserving the hierarchy authored by the reference UI.
- Removed global radius normalization. Each component now keeps its requested corner radius instead of being forced into 10/12/14 dp buckets.
- Lowered the shared text-size floor to 1sp so small labels and metadata are not silently enlarged to 12sp.
- Kept the existing theme palette mapping and native view implementation intact.

## Audit findings carried forward
- `GameShell` and `KxUi` still contain Matchday-specific chrome and component assumptions; full screen-by-screen parity is not complete.
- `KxMusicOverlay` still contains an Android WebView-based YouTube iframe implementation. This conflicts with the full-native requirement and needs a separate native playback/official integration decision; it is not silently removed in this phase to avoid breaking music behavior.
- Native UI screens need visual comparison against `source-reference/index.html` at matching viewport sizes, including popups, dropdowns, bottom navigation, settings, and Master League flows.

## Validation
- Static source patch applied to shared native UI sizing primitives.
- No Gradle build or device screenshot comparison is claimed in this phase.
