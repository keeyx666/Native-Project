# PHASE354 — Music Volume Follows Android System

## Decision
KeeyX music volume uses Android `STREAM_MUSIC` as its single source of truth. The in-app music slider, mute button, floating +/- control, and Android hardware volume keys now operate on the same system media stream.

## Changes
- `MusicPlaybackService` no longer applies a separate saved 0–100 volume gain to each MediaPlayer track. The player remains at unity gain, with only audio-focus ducking applied.
- The in-app slider reads the current system media stream level and maps it to 0–100. Moving the slider updates Android's stream volume.
- The mute control mutes the system media stream and remembers the previous nonzero level for unmute.
- The floating volume +/- controls adjust `STREAM_MUSIC`, not an isolated KeeyX preference.
- The floating volume indicator reads the system stream level.
- The visible music panel refreshes its slider/icon from the system level during its existing UI update cycle, so physical volume-key changes are reflected.
- Added `MODIFY_AUDIO_SETTINGS` permission for stream volume control.

## Preserved
- Audio focus behavior and temporary ducking remain active.
- Equalizer attachment and audio routing remain unchanged.
- Bluetooth/wired output selection remains under Android's routing policy.
- Track transitions do not add fade-in or volume ramps.
- Playlist, .Xsave, VIP and game data are not changed.

## Behavior note
Android media volume is shared by media apps. Changing KeeyX's music slider also changes the device's system media volume, as requested. Ringer and notification volume are not changed.

## Validation
CI build and unit tests must pass on this branch before merging. Real-device verification should confirm synchronization with hardware volume keys, system volume UI, mute/unmute, Bluetooth and wired output.
