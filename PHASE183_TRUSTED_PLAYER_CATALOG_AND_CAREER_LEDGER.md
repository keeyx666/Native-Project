# Phase 183 — Trusted Player Catalog Import and Career Identity Ledger

## Delivered
- Migration 017 adds a server-side career identity event ledger with unique event references and account/career/player uniqueness.
- `official-catalog-import.mjs` imports a versioned roster manifest only after HMAC-SHA256 verification with a server-held secret. It validates IDs, rejects duplicates, and performs the version update transactionally.
- `career-identity-ledger.mjs` records a generated-player identity only when called with a server-verified event and canonical evidence. It stores an evidence SHA-256 digest; no client route exposes this writer.
- Migration runner includes 017.

## Trust boundary / limitations
- Do not expose the import script or HMAC secret to Android clients. Run it only in controlled release operations.
- This phase does not add a public career-event endpoint. A trusted simulation/game-event verifier must call the ledger after checking a real in-game event; accepting a client boolean or arbitrary event JSON would defeat the trust boundary.
- The current Xsave parser and identity catalog establish structure and identity only. They do not prove a complete career history or legitimate transfers/attribute progression.
- No official player dataset, signing secret, production DB, or server deployment is included.
- `.Xsave` files remain unchanged. Offline play remains independent of competitive verification.

## Signed import envelope
`{ "payload": { "version": "2026.1", "players": [{"card_id":"...", "serial_id":"...", "source":"approved_import", "source_ref":"..."}] }, "signature": "<hex HMAC-SHA256 of JSON.stringify(payload)>" }`

Run from backend directory with `DATABASE_URL` and `CATALOG_IMPORT_HMAC_SECRET` configured:
`node src/official-catalog-import.mjs ./signed-roster.json`

## Tests
Focused tests cover refusing unverified events, recording a server-verified event with an evidence digest, and conflict handling. Full backend suite results are recorded separately after execution.

## Validation result (2026-12-14)
- Focused catalog + career ledger tests: 8/8 passed.
- Full backend suite: 97 passed, 1 failed (98 total). The existing release-contract test cannot find `.github/workflows/build-native.yml`; no new Phase 183 test failed.
- Android Gradle/JUnit, APK build, production database migration, and device tests were not run.
