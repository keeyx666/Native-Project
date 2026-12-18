# Phase 232 — Cassette Reel VSync Animation

## Change
- Cassette reel rotation now requests the next frame with `postInvalidateOnAnimation()` while playback is active.
- The animation therefore follows Android's display frame cadence instead of the 33 ms low-power animation timer.
- Reel rotation remains stopped while playback is paused and the view stops scheduling frames when detached.

## Scope and compatibility
- Only the cassette illustration's frame scheduling and rotation rendering changed.
- Audio playback, volume handling, playlist state, save data, `.Xsave`, and VIP access rules are untouched.
- The existing lightweight mode no longer suppresses cassette reel motion; this is intentional to honor the requested display-synchronized animation.

## Validation
- Source change committed. Await GitHub Actions for compile/unit-test validation; visual smoothness and battery impact still need on-device testing at available refresh rates.
