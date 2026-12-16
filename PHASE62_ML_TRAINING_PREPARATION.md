# Phase 62 — Master League Training & Match Preparation

- Added a native preparation panel to the existing weekly training screen.
- Squad readiness is calculated from saved player health data (`iml_health_v1`): injuries and fatigue at or above 50 are shown separately.
- Shows ready / tired / injured counts, a readiness bar, and a short rotation or injury-check suggestion.
- Reuses existing `NativeCareerRepository` health accessors; no new save keys or schema changes.
- Existing weekly plan, focus, individual training, player growth, fixture agenda, and save data are preserved.
- No WebView, coach portraits, or 3D player models added.
- Validation: source patch and ZIP integrity check only; Android Gradle build/device test not performed.
