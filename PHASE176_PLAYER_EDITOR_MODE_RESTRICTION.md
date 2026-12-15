# Phase 176 — Player Editor Mode Restriction

## Implemented
- Player editor repository accepts explicit OFFLINE or COMPETITIVE mode.
- COMPETITIVE mode is rejected before repository access or edits.
- MainActivity editor entry points explicitly request OFFLINE mode.
- Every editor write adds `keeyx_integrity.player_editor_used=true`, `competitive_eligible=false`, and reason `PLAYER_EDITOR_MODIFIED` to the save payload.
- `.Xsave` continues through the existing SaveFileCodec path; edits mark the document dirty so metadata is included on export.
- Added tests for competitive rejection and offline edit marking.

## Security boundary / limitations
This is a client-side policy and a save provenance marker, not a cryptographic anti-cheat system. A modified client can remove or forge JSON fields. A real competitive mode must validate save provenance and player data on a trusted server, issue signed eligibility tokens, and reject edited/unsigned saves server-side. No online competitive backend is present in this project snapshot, so no server enforcement or online matchmaking integration is claimed.

## Validation
Source-level changes and ZIP integrity are checked. Gradle/JUnit execution and device tests were not run because this environment does not have a configured Android SDK/Gradle wrapper.
