# Phase 150 - Shuffle cycle reliability

- Shuffle now uses a shuffled bag of track indexes rather than choosing a fresh random index each time.
- A track is not selected again until the remaining bag is exhausted (except when the playlist has only one track).
- The remaining bag is persisted with the queue/index/position and restored after service recreation.
- Changing away from Shuffle clears the bag; enabling Shuffle creates a fresh cycle excluding the current track.
- Normal remains sequential and stops at the final track. Repeat remains whole-playlist repeat.

Validation: source-level checks and ZIP CRC only. Gradle compilation, Android runtime playback, and device testing remain required.
