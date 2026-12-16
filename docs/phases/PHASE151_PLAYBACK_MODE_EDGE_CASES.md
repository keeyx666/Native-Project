# Phase 151 - Playback mode edge cases

- Shuffle-mode playback now uses the shuffle bag when automatically skipping an unreadable/failed track.
- Manual Previous removes the newly selected track from the remaining shuffle bag, preventing it from being immediately selected again by Next.
- Normal, Shuffle, and Repeat Playlist modes remain the three user-facing modes.
- No save-game data or player database is modified.

Validation: ZIP integrity and targeted source-pattern checks only. Gradle build and device playback tests have not been run.
