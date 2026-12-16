# Phase 182 — Player Identity Catalog and Career Lineage

## Scope
Adds a trusted, versioned official player identity catalog and a separate server-recorded lineage table for career-generated players (newgen, youth academy, regenerated). Identity matching uses the stable `card:serial` pair extracted by Phase 181; mutable career attributes are not treated as identity.

## Security boundary
- Catalog rows and lineage rows are trusted only when loaded by backend code from the database.
- No client-facing endpoint is added to register catalog entries or lineage events.
- The evaluator fails closed for missing catalog, unknown identities, invalid IDs, duplicate identities, inactive rows, and wrong catalog versions.
- This phase does not claim a live official roster feed, populated catalog, deployed database, or anti-cheat completeness.
- Legitimate generated players require a server-authored career event before they can be accepted.

## Migration
`016_player_identity_catalog.sql` creates `player_identity_catalog` and `player_identity_lineage`; migration runner includes it.

## Tests
Focused tests cover official catalog matches, server-lineage generated players, unknown IDs, inactive/wrong-version catalog rows, and malformed/duplicate inputs.

## Remaining integration
A trusted release importer must populate official catalog versions. A server-side career-event writer must create lineage records from verified game events. The competitive endpoint must load the catalog and lineage for the authenticated account/career and pass them to the evaluator. Do not accept these rows from the Android client. Existing `.Xsave` files are not rewritten.
