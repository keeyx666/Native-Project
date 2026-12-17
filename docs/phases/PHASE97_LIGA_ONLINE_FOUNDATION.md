# Phase 97 — Liga Online Foundation

- Adds persistent server-side league, season, membership, fixture, and standings tables.
- Adds a canonical competitive-player baseline table populated only by trusted release/import tooling.
- Adds a pure roster normalizer: it takes Master League player identities, ignores all mutable client player fields, and constructs online players only from server-owned canonical values.
- Missing/ambiguous canonical values or duplicate identities fail closed; an unverified player cannot enter a competitive roster.
- The Master League save is read-only in this flow; normalized output is a separate online snapshot.
- This phase adds schema and normalization foundations only. League create/join, schedule generation, standings updates, promotion/relegation, and Android screens are not wired yet.
- Run `npm run migrate` on the backend before the new tables are available.
- Node tests included; no production database migration or Android build/device test was run.
