# Phase 47 — Volume overlay size semantics

- Reinterpreted the existing `show` preference as a size scale, not a clipping/visibility fraction.
- 50% now renders the entire overlay at half its configured base size; 100% renders at full configured size.
- Removed edge clipping offsets and per-control padding that intentionally hid part of the overlay.
- Kept the existing base-size preference, side/position preferences, volume actions, bubble behavior, and club-logo rendering path.
- Updated the settings label to “Ukuran tombol” and the range to 50–100%, default 100%.

Validation: source-level checks and ZIP integrity only. Android Gradle build and device testing have not been run.
