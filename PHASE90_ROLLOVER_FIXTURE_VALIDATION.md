# Phase 90 — Rollover Fixture Validation

- Added pre-commit validation for the next season's generated domestic round-robin schedule.
- Verifies expected round count for even/odd club counts, valid unique club IDs, no club appearing twice in a round, full pair coverage, and exactly two meetings per pair across home/away legs.
- Validation runs before the old season archive, player aging, world calendar, or active season state are mutated.
- Added tests for generated even/odd schedules and a duplicate-club round.
- No Gradle build or Android device test was run.
