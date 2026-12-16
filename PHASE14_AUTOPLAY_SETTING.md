# Phase 14 — Auto-play setting

- Added a persistent `Putar musik latar otomatis` checkbox to Pengaturan > Umum.
- The checkbox reads the saved soundtrack preference and updates it immediately.
- Turning it off stops the soundtrack; turning it on starts it when the app is active.
- MainActivity continues to call soundtrack start on app resume; the saved preference gates playback.
- The user playlist/music panel remains separate and unchanged.
- Build/device validation has not been run.
