# KeeyX Internationalization — Phase 12

## Scope
- Added localized repository/validation error messages to all 9 existing locale resource sets.
- Routed known repository exception categories through Android string resources at the MainActivity presentation boundary.
- Kept repository data structures, save-file keys, player/club names, and `.imlsave` format unchanged.

## Validation limits
- XML well-formedness and resource-key parity are checked by the packaging validation.
- This is not a claim that every exception emitted by every module is localized; unknown exception text is still passed through.
- No APK build or device regression test was performed in this environment.
