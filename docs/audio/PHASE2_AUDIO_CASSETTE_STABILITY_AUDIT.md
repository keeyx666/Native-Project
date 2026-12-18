# Phase 2 — Audio, cassette and music animation stability audit

Date: 19 December 2026  
Branch: `main`

## Source audit

### Playback gain and track switching
- Per-track fade-in/fade-out ramps are absent from the active `MusicPlaybackService` path.
- `startIfReady()` applies the saved slider/mute/Audio Focus gain before calling `MediaPlayer.start()`.
- Both output channels use the same clamped `AudioVolumePolicy` gain; Audio Focus ducking is a deliberate 20% reduction.
- The service keeps an already granted Audio Focus lease when switching tracks rather than requesting focus for every new `MediaPlayer`.
- Auto-advance waits 2 seconds, then starts the next track. Manual next/previous cancels the pending auto-advance.
- Output-route changes reapply the saved gain. No route-specific speakerphone forcing was found.
- Equalizer/LoudnessEnhancer settings are separate from the slider gain. The configured loudness boost defaults to 0 mB; a nonzero user setting can intentionally increase perceived loudness.

### Cassette / disc animation
- The in-app cassette uses a shared monotonic clock and requests frames with `postInvalidateOnAnimation()`; it stops scheduling frames when playback stops or the view detaches.
- The outside-app music disc also follows display VSync and uses the same clock.
- Found one avoidable per-frame allocation: the floating disc created a new `BitmapShader` in every `onDraw()` while album art was visible.
- Fixed by creating/caching the shader only when the artwork bitmap changes and reusing its `Matrix` during drawing.

## Change applied
- `KxMusicBubble.Disc`: cached `BitmapShader` per artwork image; removed shader construction and paint shader replacement from the frame loop.

## Verification
- Static checks confirm no `BitmapShader` construction remains in the disc `onDraw()` path.
- Static inspection confirms the active playback path applies gain before start, has no automatic per-track gain ramp, retains Audio Focus during track changes, and preserves the requested 2-second automatic transition gap.
- No Gradle build, audio loopback measurement, Bluetooth/headset test, frame-time profile, or physical-device test is claimed. These require a fresh Actions build and on-device testing.

## Device regression checklist
1. Set a fixed volume (e.g. 40%) and play at least 5 different tracks in sequence; compare level at the beginning of each track.
2. Repeat with wired headset and Bluetooth speaker; confirm the selected route remains stable and the slider value does not change.
3. Test mute/unmute, slider changes, pause/resume, manual next/previous, shuffle, repeat and normal end-of-queue.
4. Open/close the in-app music panel and move the app to background; verify the cassette/disc remain synchronized and stop when playback stops.
5. Test at the device's available refresh rates; inspect heat and battery after several minutes.

