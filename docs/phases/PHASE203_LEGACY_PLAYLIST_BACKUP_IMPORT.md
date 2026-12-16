# Phase 203 — Legacy Playlist Backup and Native Import

- Added **Export Backup** to the legacy music panel. It reads `mu_playlist/songs`, exports offline Blob tracks in one `KeeyX-Playlist-Backup.json`, and preserves playlist record order, IDs, names, MIME type, and audio bytes.
- Online/stream-only records are counted but intentionally not exported because they do not contain offline audio bytes.
- Added **Import Playlist Backup (.json)** to Native Music. It validates the backup format/version, decodes each audio payload into app-private `files/music-import`, and submits those files to `MusicPlaybackService` as a Native queue.
- The service now accepts only app-private imported `file://` tracks under `files/music-import`; SAF URI permission checks remain unchanged for external tracks.
- Import is all-at-once and survives app restart through the existing persisted queue. Imported audio remains app-private and can be removed by clearing app data/uninstalling.

## User migration steps
1. Open the old/legacy KeeyX app and open Music.
2. Tap **Export Backup** and save `KeeyX-Playlist-Backup.json`.
3. Transfer that JSON file to the device running KeeyX Native.
4. Open Native Music & Audio → **Import Playlist Backup (.json)** and select the backup.
5. Confirm the imported queue and playback.

## Validation
- Backend automated tests: 106/106 pass.
- Static project audit: 10/10 pass.
- All inline legacy JavaScript blocks pass `node --check`.
- Android APK build/device playback not run in this environment; verify through the included GitHub Actions workflow and on-device playback.
