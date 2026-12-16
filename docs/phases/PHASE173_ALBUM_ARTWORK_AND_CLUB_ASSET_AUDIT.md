# Phase 173 — Track Artwork and Club Asset Integration

## Implemented
- Floating music popup now displays embedded album artwork from the currently selected SAF audio URI.
- Artwork extraction runs on a worker thread; UI updates are posted to the main thread.
- Artwork requests carry a generation token so an older track's slow metadata read cannot overwrite the currently selected track.
- Missing artwork, inaccessible SAF content, malformed queue JSON, and metadata errors fall back to the bundled KeeyX icon.
- Artwork is refreshed when the persisted queue index/URI changes and retains the existing playback-state animation.

## Club crest audit
- The Phase 172 project contains only the KeeyX app icon assets in Android drawable resources; no verified club-crest collection or identity-to-asset manifest was found in this source tree.
- No invented or guessed crests were added. Existing club identity/data remains unchanged. A real crest integration requires a verified asset set and stable club IDs.

## Validation and limitations
- Source contract checks verify the SAF URI is read from the persisted queue, metadata extraction is off the UI thread, stale requests are rejected, and a bundled fallback is used.
- ZIP integrity is checked for both the project archive and repository wrapper.
- Android Gradle build and on-device tests are not claimed; this environment does not provide a configured Android SDK/Gradle wrapper.
