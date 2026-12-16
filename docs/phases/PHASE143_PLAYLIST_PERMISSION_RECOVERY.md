# Phase 143 — Playlist Permission Recovery

## Changes
- File selection now checks each URI independently instead of failing the entire playlist when one item cannot be granted/opened.
- Persistable read permission is requested only when the picker result advertises the persistable grant flag.
- Each selected URI is probed before it is sent to the playback service; inaccessible items are skipped and counted in the user message.
- Playback service validates persisted read permission and opens each URI before restoring it after process recreation. Revoked or unavailable URIs are dropped from the restored queue and the cleaned queue is persisted.
- The active queue similarly accepts only readable URIs.

## User-visible behavior
If a music provider revokes access, moves/removes a file, or no longer exposes it, KeeyX skips that item instead of repeatedly failing the whole queue. The user can select the file again to restore access.

## Verification
- Source-level inspection and ZIP integrity check only.
- Android Gradle compilation and device/provider tests have not been run in this environment.
- Providers that do not support persistable URI grants will not survive process restart; the app will ask the user to select those files again.
