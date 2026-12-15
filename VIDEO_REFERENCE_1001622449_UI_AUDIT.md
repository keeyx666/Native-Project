# KeeyX UI Reference Audit — Video 1001622449

## Reference scope
- Source recording: `1001622449.mp4` (15.68 seconds, portrait 720x1280).
- This document records visible UI behavior only. It does not assert that unobserved controls or backend behavior work.
- Preserve all existing KeeyX features and native data workflows. Visual changes must not replace or remove save, player, squad, club/league, transfer, finance, contract, theme, account, wallet, or music functionality.

## Visual language observed
- Dark near-black / deep maroon page background.
- Dark maroon-brown content panels with subtle borders and rounded corners.
- Muted rose/red primary action buttons, full-width, rounded, vertically spaced.
- White primary text, muted gray secondary text, rose section labels/accent.
- KeeyX wordmark with red X and tagline: “Your Football Save, Your Control.”
- Long vertical scroll layout with comfortable side margins and consistent button sizing.

## Screens and flow visible in the recording
1. Android system file picker displays audio files in list view; selected tracks show selection indicators.
2. KeeyX home screen displays account/VIP, wallet, native music, save manager and native football-management entry points.
3. Save manager exposes `.Xsave` import/export and password change, plus player, club/league, squad, finance, transfer, contract, and club-theme screens.
4. Native music screen shows Back to Home, Choose Music Files, Play/Resume, Pause, Next Track, Previous Track, playback mode, Stop Player, and Volume slider.
5. Music screen explanatory text says playback can continue in background and controls are available in Android notifications.
6. A system confirmation/dialog appears in the recording. Its exact intent is not inferred beyond the visible prompt.

## Current source comparison
- `app/src/main/java/com/keey/x/MainActivity.java` already defines the KeeyX wordmark/tagline, deep theme-driven page, account and wallet actions, `.Xsave` manager, football-management entry points, and native music screen.
- `app/src/main/res/values/strings.xml` includes the Android music player title.
- The native music screen is still a basic control surface. Existing project status notes identify floating music popup and complete legacy playlist/settings parity as unfinished.
- The video therefore serves as a visual and interaction acceptance reference, not evidence that all legacy features are already migrated.

## Acceptance checklist for future UI parity work
- [ ] Keep the dark maroon / rose theme and typography hierarchy consistent across home, save manager, and music screens.
- [ ] Preserve all currently available buttons and their underlying actions.
- [ ] Preserve `.Xsave` as the preferred import/export format and keep original save data intact.
- [ ] Keep audio selection in Android Storage Access Framework; do not replace with hard-coded file paths.
- [ ] Keep playback in the native service with notification/media-session controls.
- [ ] Restore the floating music popup and synchronize it with the same native playback queue and state; do not create a second independent player.
- [ ] Keep playback mode labels and volume controls synchronized between the music screen, popup, and notification.
- [ ] Verify responsive scrolling and touch targets on real Android devices.
- [ ] Run Gradle/JUnit and device tests before declaring parity or release readiness.

## Known limits
- This audit does not implement the missing floating popup or claim complete UI parity.
- No Gradle build or physical-device test is performed by this document.
