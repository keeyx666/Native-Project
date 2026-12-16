# KeeyX Background Soundtrack

Soundtrack is separate from the user Music Panel and its playlist. The app scans this app-private folder:

`Android/data/com.keey.x/files/soundtrack/`

Supported formats: M4A, MP3, OGG, WAV, FLAC, AAC. Put only recordings you own or are licensed to distribute/use there. Tracks are shuffled without repetition until each track has played once, then a new shuffled cycle begins. Playback pauses when KeeyX leaves the foreground and resumes when it returns. No audio files are bundled in this source ZIP.

The soundtrack preference key is `keeyx_background_soundtrack/enabled` (defaults to true). It does not alter the existing Music Panel playlist, service, notification, or controls.
