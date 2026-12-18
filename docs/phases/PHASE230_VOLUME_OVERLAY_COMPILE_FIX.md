# Phase 230 — Volume overlay compile fix

## Finding
GitHub Actions failed during Java compilation in VolumeService.applyStyle(): the overlay's hidden-offset value was referenced by the logo background setup before its local declaration.

## Change
- Calculate the hidden horizontal offset immediately after reading the overlay size and display settings.
- Reuse that same value for the logo background and final overlay X position.
- Remove the later duplicate local declaration.

## Validation
- The compile error reported by the previous Actions run is directly addressed at source level.
- A new CI run is required to confirm compilation and the remaining unit tests/build steps.
- No overlay sizing, visibility, alignment, or user preference formula was intentionally changed.
