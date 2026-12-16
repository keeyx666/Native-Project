# Phase 72 — Volume Button Auto-Start

- Added BOOT_COMPLETED and MY_PACKAGE_REPLACED receiver.
- Restores VolumeService only when the user previously enabled the floating volume button, overlay permission remains granted, and VIP entitlement is active.
- Existing START_STICKY behavior remains responsible for system process recreation.
- Android force-stop is an OS-level stop state: no app receiver/service can auto-start again until the user launches the app manually.
- No music playback or notification code was changed.
