# Phase 231 — Reuse Player Views in Master League Lists

## Changes
- Cache each player's parsed `JSONObject` once while preparing the individual-training ordering.
- Reuse the cached player data when building training rows instead of parsing/fetching it a second time.
- Cache bench-player views and overall ratings during squad preparation, then reuse them while sorting and rendering the bench.

## Compatibility
- No save keys, `.Xsave` serialization, player attributes, squad selection, training assignments, or VIP rules were changed.
- Sorting and displayed player information remain based on the same `_overall` values and player records.

## Validation
- Source-level patch only. GitHub Actions must complete to verify compilation and unit tests; runtime smoothness still requires testing on a device with a representative save.
