# Phase 233 — Two-Second Gap Between Tracks

## Change
- Natural playlist auto-advance now waits 2 seconds after a track completes before starting the next track.
- The delay is cancellable: manual Next/Previous and player release cancel any pending auto-advance.
- If the user pauses or stops during the gap, the delayed callback checks playback intent and does not restart audio.
- End-of-playlist behavior in Normal mode is unchanged; Repeat and Shuffle continue to use their existing queue policies.

## Compatibility
- No playlist format, URI permission, playback position, `.Xsave`, or VIP data changed.
- Manual track selection remains immediate; only natural completion auto-advance receives the gap.

## Validation
- Source patch committed. GitHub Actions must validate compilation/tests. Device testing is still required for Bluetooth/headset route behavior and perceived transition smoothness.
