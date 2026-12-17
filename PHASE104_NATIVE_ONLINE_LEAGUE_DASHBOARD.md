# Phase 104 — Native Online League Dashboard

- Replaced the old informational Online page with a native Android dashboard.
- Added account summary: titles, podiums, promotions, relegations, and KeeyX reward points.
- Added current league/division/season/member status.
- Added live standings preview (top 10), upcoming/recent fixture preview, and movement result panel.
- Added manual refresh; requests run on a background executor and UI updates return to the main thread.
- Added NativeOnlineApiClient calls for `/v1/online/leagues/mine`, `/fixtures`, `/standings`, `/movements`, and `/stats`.
- Dashboard can open without a local save so users can inspect their online account; the existing matchmaking panel remains visible when a save is loaded.
- No changes to offline Master League save data or competitive roster normalization.
- Static source checks passed. Gradle/Android build and device tests were unavailable in this environment (no Gradle wrapper, Gradle installation, or Android SDK).
