# KeeyX Adversarial Security Audit

Audit scope: `KeeyX-Update`, reviewed 2026-12-22. This is a source-level review, not a penetration test against a deployed service.

## Verified protections

- External `.Xsave` imports and Cloud downloads use the strict schema-2 Ed25519 verifier.
- Cloud upload requires a valid signature and checks the payload digest and revision under a transaction.
- The signing endpoint requires an authenticated account, caps the request at 70 MiB, and applies persistent per-account quotas (5 requests/minute and 100/day).
- The private signing key is loaded by the backend; the Android build contains only the public key configuration.
- Native CI run [#50989446338](https://github.com/keeyx666/Native-Project/actions/runs/50989446338) passed unit tests, debug APK compilation, and backend Cloud-save validation on commit `e68b24846699c2274d2f9f372adcf8286934a24f`.

## Findings

### Critical design limitation: signing is not proof of an honest save

`POST /v1/xsave/sign` accepts an authenticated account's structurally valid unsigned schema-1 snapshot and signs it. It does not compare the submitted career against a server-authoritative revision or validate every gameplay mutation.

Impact: an account holder can modify a structurally valid save before submitting it for signing. The resulting signature protects that submitted content from later modification, but does not prove that the content was produced only by legitimate gameplay.

This distinction must remain explicit:
- Ed25519 detects edits made after signing.
- It does not establish that the data was honest before signing.
- Structural validation and account authentication are not anti-cheat validation.

Recommended production architecture:
1. Keep offline career saves separate from competitive eligibility.
2. Permit official competitive snapshots only when generated or validated by authoritative server state.
3. Bind signatures for competitive snapshots to an immutable server revision and account/season context.
4. Do not silently disable offline export or offline VIP editing to achieve this; define a separate offline integrity/trust class first.

### High: online match reports are client-consensus, not authoritative simulation

`onlineMatchResult` validates each report against the match roster and waits for both accounts to submit identical normalized reports. The server then derives scores and statistics from that shared report.

Impact: this detects mismatches and unilateral inconsistent reports, but two colluding or modified clients can agree on a fabricated result. Matching reports are not proof of a match outcome.

Recommended production architecture: server-authoritative simulation or verifiable event/replay validation before results affect league tables, player statistics, rewards, or All Rank.

### All Rank: points-only behavior is already present in the reviewed branch

The current `KeeyX-Update` code marks All Rank matches with `all_rank_points_only`, skips GM entry debits and GM rewards for that mode, and awards 3/1/0 standings points. The GM entry-fee path applies to non-fixture league matchmaking, not All Rank. No All Rank betting-removal patch is required based on this source snapshot.

## Deployment prerequisites

- Configure `XSAVE_ED25519_PRIVATE_KEY_PATH` and `XSAVE_ED25519_KEY_ID` securely on the backend.
- Configure the matching pinned public key and key ID in the Android build.
- Never commit the private key.
- Node.js and Android now include matching canonicalization boundary vectors for negative zero, decimal/scientific notation, 1e20/1e21, and the maximum safe integer. A full signed fixture round-trip across the two runtimes remains a separate integration test.

### Open integration risk: integer precision across JSON runtimes

The Node signing endpoint parses the decompressed save with JavaScript JSON.parse, while Android parses the same JSON with org.json. An integer token such as 9007199254740993 is outside JavaScript's exact-integer range: JavaScript rounds it to 9007199254740992, while Android's JSON parser can retain it as a 64-bit integer. The two runtimes can therefore produce different canonical JSON bytes for the same source file.

Impact: a valid signature produced on one runtime may fail verification on the other for saves containing out-of-range integer tokens. Existing boundary vectors cover the maximum safe integer but do not cover this next integer.

Required resolution before claiming full cross-runtime canonicalization:
1. Define an explicit numeric policy for .Xsave (prefer safe integer bounds for integer-valued fields, or lossless numeric-token handling).
2. Enforce that policy before signing and before Android verification; do not silently round values.
3. Add a shared raw-JSON fixture containing 9007199254740993 and assert identical accept/reject behavior and canonical bytes in Node.js and Android.
4. Keep existing valid decimal/scientific-number vectors, including 1e20 and 1e21, passing under the chosen policy.

This is recorded as an open compatibility risk, not a confirmed production exploit. No numeric behavior was changed in this audit update.

## Scope limitations

This review did not perform live endpoint testing, production-key inspection, database penetration testing, APK reverse engineering, or a full replay of match-engine behavior. No claim is made that a deployed account or server has been compromised.


## Follow-up implementation status

- All Rank match-level stakes and stake-scaled payouts have been removed from the active Android API and UI. New All Rank matches are flagged points-only and award 3/1/0 standings points without GM debit or match rewards. Legacy pending/settled matches retain their historical settlement fields.
- The Xsave signing endpoint now enforces persistent per-account quotas of 5 requests per minute and 100 per UTC day.
- Backend test suite and clean PostgreSQL 16 migration-chain checks passed on commit `0bdaf6432c1279905ad3edbbc7fb0ee7b19096d8` (workflow [#50991473603](https://github.com/keeyx666/Native-Project/actions/runs/50991473603)).
