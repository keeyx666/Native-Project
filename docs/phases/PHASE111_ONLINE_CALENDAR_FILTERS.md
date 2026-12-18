# Phase 111 — Online Season Calendar Filters

- Added native calendar filters for all fixtures, scheduled/unplayed fixtures, and played fixtures.
- Added club filter that derives club names from the current server fixture snapshot.
- Added round filter using the official round numbers supplied by the server.
- Filtered results retain round grouping and played/total counts; empty results are handled explicitly.
- No kickoff dates or times are fabricated; the calendar remains round-based until the API supplies timestamps.

Validation: source-level brace/parenthesis balance and ZIP integrity checked. Android Gradle build/device test not run in this environment.
