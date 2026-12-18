# KeeyX Native — Phase 1 Startup & Performance Audit

Date: 19 December 2026  
Branch: `main`

## Changes applied

1. `KxSplash`: hoisted the static decorative band definitions out of the frame loop; cached the line, shine, and progress gradients; reused a `Matrix` for shine translation; cached the footer string.
2. `MainActivity`: delayed construction of the Home screen until the splash callback. Account setup, music control installation, and performance configuration remain in startup; the initial Home view is no longer built underneath the intro animation.

## Source-level audit findings

- Home screen creation is synchronous in `GameShell.renderCurrent()`; delaying it until after the splash removes competition with the intro animation but does not make Home rendering asynchronous.
- Club crest reads, image decoding, and downloads are dispatched to the `ClubCrests` worker pool. Memory and disk caches, request de-duplication, and failed-lookup backoff are present.
- The VIP corner crest is only requested when VIP is active. The callback updates the intended card background, not a free-floating Activity overlay.
- `PlayerNames` reads a 122 KB TSV lazily. This is small, but the first lookup can parse it synchronously; profile this on device before changing its loading semantics.
- `KxPromo.refresh()` performs network work on a background thread, has a 30-minute check interval, and uses cached promo data offline.
- Save open/decompression and export/encryption already run on background workers; player view parsing is cached by `NativeCareerRepository` (documented in Phase 212).

## Verification

- Static source inspection confirms splash gradients are not constructed inside `onDraw()`.
- Static source inspection confirms the initial Home render is invoked from the post-splash callback.
- No Android Gradle build, APK, frame-time measurement, memory profile, or physical-device test is claimed by this audit. GitHub Actions must compile the new commits, followed by a device test on the target phone.

## Next checks

1. Build debug APK and resolve any compile/test failures.
2. Measure cold start, Home first-render duration, memory (PSS), and frame jank on device.
3. If Home remains heavy, profile individual sections before deferring content or changing cache policy; preserve all existing UI and features.
