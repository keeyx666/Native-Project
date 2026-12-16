# Phase 200 — Native Music Queue Recovery Gate

## Finding
The Native `MusicPlaybackService` owns a separate SAF URI queue persisted in `keeyx_native_music.queue_json`. The legacy playlist is stored in IndexedDB (`mu_playlist`, object store `songs`) in `baseline/legacy-hybrid/index.html`. The current Native music screen exposes `ACTION_OPEN_DOCUMENT` and sends selected URIs to the service. There is no implemented migration bridge that converts the legacy IndexedDB song blobs/records into persistable Native SAF URIs. Therefore a legacy UI count (for example, 250 songs) is not proof that the Native service has playable audio URIs.

## Change
When Play/Resume is requested while the Native queue is empty (including after stale or revoked URI grants are filtered during restore), the service now gives a clear user-facing message to reselect files through **Choose Music Files**. It no longer silently remains paused while presenting a Play action. Existing playback, focus, volume, shuffle, repeat, and notification logic is unchanged.

## Required user validation
1. Open Native Music & Audio.
2. Choose Music Files and select audio files from the device document picker.
3. Confirm the selected count toast, then press Play/Resume.
4. Confirm audible playback, Pause/Resume, Next/Previous, and notification controls.

## Not claimed
This phase does not claim automatic import of the legacy IndexedDB playlist, nor does it claim device playback has passed. Automatic legacy playlist migration requires a deliberate transfer of the legacy song data/permissions and is still outstanding. Android device playback must be verified on the user's phone.
