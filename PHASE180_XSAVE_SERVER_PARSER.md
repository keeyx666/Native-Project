# Phase 180 — Encrypted .Xsave Server Parser Foundation

## Implemented
- Added `backend/src/xsave-server-parser.mjs` compatible with the Android `SaveFileCodec` KXSV2 container: AES-256-GCM, PBKDF2-HMAC-SHA256 (210,000 iterations), 16-byte salt, 12-byte nonce, and `KXSV2` AAD.
- Decrypts and validates the gzip JSON envelope and embedded `career.sourceSave` (`73ml-save`) table/row contract.
- Enforces compressed-input, decompressed-output, table-count, row-count, and row-width bounds.
- Clears the derived key buffer and does not persist the supplied password.
- Added tests for valid parsing, wrong password, ciphertext tampering, malformed envelope/table rows, and invalid/oversized inputs.

## Security and product limits
- This is a parser foundation, not a live API route and not a complete anti-cheat implementation.
- The parser intentionally always returns `competitiveEligible: false` with `official_player_mapping_not_implemented`.
- Inspection of the supplied save format shows many game-specific tables and nested JSON records. A trusted mapping from owned player IDs/serials to authoritative player catalog entries and legitimate career progression has not yet been implemented. Comparing a static roster wholesale would incorrectly reject valid transfers and career development.
- The user's .Xsave password must never be logged or stored. Any future upload route must require authenticated TLS, strict request/body limits, rate limits, short-lived in-memory password handling, and must not retain the raw save unless the user explicitly opts into storage.
- The Android client and live server are not connected/deployed in this phase. No APK or device test is claimed.

## Validation
- New parser tests: 4/4 passed.
- Full backend test suite: 85 passed, 1 failed. The known existing failure is a missing `.github/workflows/build-native.yml` referenced by `native-release-contract.test.js`.
