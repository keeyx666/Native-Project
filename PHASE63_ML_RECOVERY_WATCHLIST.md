# Phase 63 — Master League Recovery Watchlist

- Added a native recovery-priority list below the weekly preparation summary.
- Lists up to five players with an injury or fatigue of 25% and above; injured players are prioritized, then fatigue level.
- Shows player name, recovery status, and saved fatigue percentage.
- Reads existing `iml_health_v1` data through `NativeCareerRepository`; does not modify health values, add save keys, or change save schema.
- Existing weekly plan, individual training, focus, player growth, season agenda, and preparation summary remain in place.
- No WebView, coach portraits, or 3D player models added.
- Validation: source-level patch review and ZIP integrity check; Android Gradle build/device test not performed.
