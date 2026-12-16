# Phase 70 — Master League Squad Interaction Polish

- Improved native drag feedback for starter and bench player cards: subtle lift, scale, opacity, haptic cue, and short settle animation.
- Kept tap-to-select/swap and long-press player detail behavior.
- Kept slot assignment/swap routed through `NativeCareerRepository`, preserving the existing save-backed squad order.
- No save schema changes and no changes to the music player/cassette animation.

Validation: source-level patch applied; ZIP integrity checked. Android Gradle build and on-device drag testing remain pending.
