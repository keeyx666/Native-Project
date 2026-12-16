# Phase 21 - Tattoo profile binding

- Connected the existing player-figure tattoo renderer to both scout-report and player-detail views.
- Tattoos render only when the player JSON explicitly supplies `tattoos: true` or `has_tattoos: true`.
- Missing fields default to false; no tattoo status is guessed from a player's name or appearance.
- Tattoo pattern variation remains deterministic per player name.

Verification: source-level call-site check and ZIP integrity check only. Android Gradle build and device rendering test have not been run.
