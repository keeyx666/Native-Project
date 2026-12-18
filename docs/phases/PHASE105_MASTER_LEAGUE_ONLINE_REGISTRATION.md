# Phase 105 — Automatic Master League Registration

- Added a native `Daftar Liga Online` action to the Online dashboard.
- Registration requires a signed-in KeeyX account and an opened Master League save.
- The client collects player identity only (`card_id`, `serial_id`) for players whose `club_id` matches the active ML club; it does not submit edited player attributes.
- The server's existing `/v1/online/leagues/register` endpoint resolves every player against the trusted canonical baseline and rejects incomplete/unknown identities. It returns the assigned system division and pool.
- Registration runs off the UI thread; progress and errors are shown in the dashboard. Existing membership is handled idempotently by the server.
- Added native API client method and readable errors for missing canonical roster data.
- Backend syntax check passed; online league unit tests 7/7 passed.
- Java source structural checks passed (balanced braces/parentheses). Android/Gradle compilation and device testing were not possible: no Gradle wrapper/install or Android SDK in this environment.
- Live database migration and real server registration were not run.
