# KeeyX Phase 140 — Audio Focus & Playback State

## Scope
Harden the native `MusicPlaybackService` state machine so playback does not start unless Android grants audio focus, delayed focus gain is handled, transient interruptions can resume, and permanent focus loss does not unexpectedly restart music.

## Changes
- Added explicit `playbackRequested` and `hasAudioFocus` state.
- Check the result of `requestAudioFocus` before starting MediaPlayer.
- Accept delayed focus gain on Android 8+ and resume only when the user still has playback requested.
- Pause and remember intent on transient focus loss.
- Clear playback intent on permanent focus loss, explicit pause, stop, and player errors.
- Restore the user's saved volume after ducking/focus gain.
- Keep Android in control of media routing; no forced speakerphone or call-audio mode is used.

## Validation
- Source-level review completed.
- ZIP integrity check completed.
- Gradle compile, emulator test, physical-device test, phone-call interruption test, and Bluetooth route test have **not** been run in this environment. Do not treat this phase as device-verified.

## Known boundary
Android audio focus governs this app's media playback. It cannot force the remote-call audio route selected by Android/Telecom or the Bluetooth device.
