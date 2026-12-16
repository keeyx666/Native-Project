# KeeyX Audio Fix Integration

## Applied in this package
- Sleep timer expiry now fades the HTML music element linearly over 3 seconds before stopping playback.
- Cancelling/changing the sleep timer during a fade restores the pre-fade volume.
- Native `MusicPlaybackService` now handles permanent focus loss, transient focus loss, duck requests, and focus gain. It resumes only when playback had been active before a transient interruption.
- Playback remains tagged as `USAGE_MEDIA`; no forced speakerphone mode or manual Bluetooth routing is introduced. Android remains responsible for A2DP routing.

## Important limitation
An incoming cellular call's voice route (earpiece / phone speaker / Bluetooth HFP) is controlled by Android Telecom and the connected device. This patch manages KeeyX media playback focus; it does not redirect the call's voice to a Bluetooth speaker. A2DP media output and HFP call audio are separate Bluetooth profiles. Verify with a real call and the target speaker/headset.

## Validation
Static source patch only. Gradle build and physical-device tests have not been run in this environment.
