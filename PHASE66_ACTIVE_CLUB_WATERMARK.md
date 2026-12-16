# Phase 66 — Active Club Logo on Panels & Dialogs

- Added the active club crest as a subtle watermark in the upper-right corner of floating settings/display panels.
- Removed the VIP-only restriction from the dialog watermark; active club branding is shown for every account tier.
- Dialog and panel watermarks use the existing crest cache and fetch the crest asynchronously when it is not cached.
- Existing panel actions, dialog actions, active theme colors, and save data are unchanged.
- Dropdown-style AlertDialogs created through `KxDialog` inherit the same club watermark.

Validation: source-level changes only. Android Gradle build and on-device visual verification are still required.
