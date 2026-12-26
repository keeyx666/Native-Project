# PHASE401 — Online Result Authority, Anti-Cheat and Moderation Coverage Audit

**Tanggal audit:** 26 Desember 2026 (Asia/Jakarta)  
**Repository:** `keeyx666/Native-Project`  
**Branch:** `keeyx-gptx`  
**Status:** **PARTIAL — RELEASE BLOCKER**  
**Audit type:** read-only source and migration review; no production enforcement or live match records changed.

## Implementation update — 26 December 2026, Gptx

**Update status:** Live Match result authority implemented at source level; PHASE401 remains PARTIAL / RELEASE BLOCKER.

The original audit below records the pre-implementation state. The following changes supersede its statements about the Live Match result path only; the non-Live, competitive-save and moderation findings remain open.

### Live Match server result path

For online matches with the stored live flag set to true, the result endpoint no longer trusts a goals/cards/saves report from either participant. It loads the locked match row, its canonical home/away snapshots and nonce seed, then reads the ordered online_live_events rows and replays a deterministic 90-minute server engine. The resulting goals are normalized against the stored roster and used by the existing settlement transaction for player statistics, GM rewards and All Rank/league updates.

The server replay is versioned as keeyx-live-poisson-v1 and was ported against the Java LiveEngine golden vector. The regression fixture expects seed 6622148385680841576, score 2–1 and the exact three goal events. The engine validates the stored 11+13 player snapshots, roster uniqueness, event sequence, minute, side, tactics, and substitutions. It rejects a forged substitution payload that does not match the stored bench player.

The result is persisted in online_match_results by migration 056. The attestation binds match ID, engine version, seed, canonical team-snapshot SHA-256, event-log SHA-256, score and goals. Its HMAC-SHA256 key is selected from the dedicated server-only ONLINE_RESULT_HMAC_KEYRING using ONLINE_RESULT_HMAC_ACTIVE_KEY_ID; it is intentionally independent of OTP_HMAC_SECRET. Key IDs are stored with receipts, and prior keys must remain in the keyring while historical receipts need verification. Live result finalization fails closed if the active key is missing. A retry after successful settlement reloads the receipt and verifies it with the key ID recorded on that row instead of settling statistics or rewards a second time.

The Android Live Match client now calls reportLive with a protocol marker only; it no longer sends its locally generated goals array. Once a verified server receipt returns, the UI displays the server score and marks any local/server display mismatch. Failure to obtain a valid receipt is not presented as a successful ranked result.

### Verification evidence and limits

- Backend tests, including five deterministic engine/attestation tests and a cross-layer settlement contract test: SUCCESS on the latest backend test run after the name-sanitizer correction.
- PostgreSQL 16 clean install applying the complete migration chain through 056: SUCCESS.
- Java/JavaScript golden vector: exact expected seed, score and goal event parity is asserted in the backend test suite.
- Native unit tests and isolated capacity run are still in progress as of this update; do not treat them as completed.
- A two-authenticated-device Live Match session against a running API has not yet been exercised. Source tests and clean database install do not prove physical-device timing, network reconnection or end-to-end gameplay behavior.

### Remaining PHASE401 release blockers

1. Non-Live matchmaking (live=false) deliberately retains the prior two-client report comparison. Two colluding clients can still submit the same fabricated report. This path needs its own compatible authoritative simulation/input model before it can be marked PASS.
2. Competitive-save eligibility remains fail-closed because the server still passes serverVerifiedRoster=false. Do not relax it based on client digests; trusted save parsing and roster/lineage verification are still needed.
3. Chat report/block/remove/mute is present, but a full player-account warning/restriction/suspension/ban lifecycle, session revocation, ban history, appeal submission/review and reversal flow remains unimplemented.
4. The server HMAC receipt is an internal server attestation. It is not a public-key signature that an offline client can independently verify. The authoritative decision and settlement remain server-side.

**Current decision:** Live Match result authority is SOURCE PASS with automated tests and migration validation; Live two-device E2E is NOT TESTED. Non-Live authority is BLOCKED. Competitive-save remains FAIL-CLOSED / NOT COMPLETE. Ban/appeal is NOT IMPLEMENTED. Therefore PHASE401 remains PARTIAL / RELEASE BLOCKER.

---

## 1. Executive result

KeeyX already has meaningful online integrity controls: queue entry is tied to server-owned roster/profile snapshots, submitted teams are canonicalized, live tactical/substitution actions are validated and recorded, match reports are structurally checked against the stored squads, and both participants must submit the same normalized report before the server settles the match.

Those controls do **not** yet prove that the reported score and player events actually happened. The result endpoint accepts client-authored reports from the two participants. Two colluding clients can submit the same fabricated report; equality between the reports is not an independent source of truth. The server then derives statistics, GM rewards and All Rank points from that agreed report.

The competitive-save gate is fail-closed, but the current route explicitly calls the policy with `serverVerifiedRoster: false`; therefore no submitted save can currently become eligible through this endpoint. That is safer than trusting a client-provided digest, but it is not a completed competitive-save verification feature.

Chat moderation supports report, block, message removal and temporary chat mute, with role-gated admin review and audit events. The reviewed server source and registered migrations do not expose a player-account ban/suspension lifecycle, ban history or appeal workflow. A chat mute is not an account ban.

**Release decision:** do not claim server-authoritative match results, complete anti-cheat, complete competitive-save eligibility, or a full ban-and-appeal system. These remain explicit release blockers under the Final Development & Release Directive sections 3, 5, 6, 11, 12 and 22.

## 2. Evidence reviewed

The following source paths were read on `keeyx-gptx`:

- `backend/src/server.js`
  - `onlineQueueJoin()`
  - `onlineLiveAction()`
  - `onlineMatchResult()`
  - `validateCompetitiveSave()`
  - `chatReport()`, `chatBlock()`, `reviewAdminChatReport()`
  - `requireAdmin()`
- `backend/src/online-match.mjs`
  - `sanitizeTeam()`
  - `normalizeGoals()`
  - `normalizeMatchReport()`
  - `validateLiveAction()`
  - `statRows()`
- `backend/src/competitive-save-policy.mjs`
  - `evaluateCompetitiveSave()`
  - `rosterDigest()`
- `backend/src/global-chat.mjs`
  - room/message/report normalization
- `backend/src/migrate.js`
  - registered migration chain through `055_vip_annual_price_constraint.sql`
- Current migration registration and source search for ban, suspension, restriction and appeal concepts.

This phase is a source-level review. It does not claim that every branch has been exercised against a live account or that abuse scenarios have already been tested end-to-end.

## 3. Online team and live-action controls — PARTIAL PASS

### Existing controls

1. `onlineQueueJoin()` loads the player's server-side Online League roster snapshot or All Rank profile before accepting a team.
2. `buildCanonicalOnlineMatchTeam()` binds the submitted team to that stored profile. The normalized team must contain 11 starters and 13 substitutes.
3. `sanitizeTeam()` bounds player fields, removes duplicate player keys and does not accept client-supplied manager bonuses or fitness multipliers.
4. Opponent queue data is revalidated against the opponent's own stored roster/profile before a match is created.
5. `onlineLiveAction()` locks the match row, checks participant ownership, checks the match clock/status and validates the submitted tactical or substitution action against the stored team and prior events before inserting it into `online_live_events`.

### Remaining limitation

The live-action endpoint currently records validated tactical/formation and substitution events. It does not, by itself, constitute a deterministic authoritative simulation of goals, shots, fouls, cards, keeper saves or the final score. These events must not be treated as a verified replay of the entire match.

**Status:** roster authority and live-action validation are implemented at source level; independent match-result authority remains unproven.

## 4. Match result and statistics authority — RELEASE BLOCKER

### Current behavior

`onlineMatchResult()` currently:

1. authenticates that the caller is one of the two match participants;
2. locks the `online_matches` row and checks that the match remains pending;
3. waits until the 90-minute clock for live matches;
4. normalizes the submitted goals/cards/saves against the stored roster;
5. stores one report per participant;
6. waits until both reports exist;
7. compares them with `sameReport()`;
8. voids the match if reports differ; or
9. derives player statistics, score, rewards and All Rank standings from the agreed report.

This stops a single participant from settling a different report when the opponent submits a conflicting report. It is a useful consistency check, but it is not proof that the report matches the simulation. The Android `NativeOnlineApiClient.report()` currently sends only a `goals` array to this result endpoint; it does not submit a signed replay or server-verifiable input/event trace. A server-side `simulateScheduledFixture()` exists for automatic scheduled fixtures, but that separate worker path is not invoked by `onlineMatchResult()` and does not independently verify human-played match reports.

### Attack/failure case not blocked by the current contract

Two collaborating or compromised clients can submit the same fabricated but structurally valid report. Since the server has no independently verified event stream or deterministic replay result to compare against, matching reports can still be false. The server can then write the fabricated score/statistics and use the score to calculate GM rewards or All Rank points.

The current code therefore cannot yet claim that online results are server-authoritative or that client score manipulation is fully prevented.

### Required safe implementation path

- Define a canonical, versioned match-start snapshot containing both server-canonicalized teams, game rules, match seed, engine/version identifiers and the allowed event model.
- Make the server or a trusted deterministic simulation service the authority for match outcomes. Client messages must be commands/input evidence, not final score declarations.
- Persist a canonical ordered event stream with server sequence numbers, timestamps, per-side authorization, idempotency keys and integrity hashes. Reject late, duplicate, out-of-order, impossible or roster-inconsistent events.
- Produce a server-signed result record from the verified simulation/replay. Bind that record to the match ID, engine/rules version, canonical team digests, final score, player events and settlement decision.
- Make statistics, GM rewards, league tables and All Rank consume only the verified result record. Keep the current DB transaction/idempotency boundary; do not create a second settlement path.
- Provide an explicit compatibility decision for existing pending matches before changing the result contract. Never re-settle completed historical matches.
- Test two-client collusion with identical fabricated reports, forged goals, invalid player identities, impossible event order, duplicate result submission, stale match IDs, reconnect/replay and settlement retries.

Until these controls are designed, implemented and independently tested, do not label the current pairwise report process “anti-cheat complete”.

## 5. Competitive-save verification — FAIL CLOSED / FEATURE NOT COMPLETE

### Current behavior

`evaluateCompetitiveSave()` rejects a save when Player Editor was used, when the roster version or digest is invalid, when an active server baseline is unavailable, or when the digest does not match.

The policy deliberately states that a client-provided digest is not proof of the save payload. In `validateCompetitiveSave()`, the current route passes `serverVerifiedRoster: false` unconditionally. As a result, the endpoint returns `eligible: false` with `server_verification_unavailable` for an otherwise valid request.

### Decision

This is a correct fail-closed safety state, not completed validation. Do not change the flag to true based on the client digest. A trusted Xsave parser must decrypt/verify the submitted save, extract player identity and editor lineage, compare the actual roster to an active server baseline, and produce a server-owned validation result before competitive eligibility can be enabled.

Required tests include tampered save bytes, invalid signatures/envelopes, roster identity mismatch, Player Editor lineage, stale baseline, account switching, duplicate submissions and valid/invalid save round trips.

## 6. Chat moderation coverage — PARTIAL PASS

### Existing controls

- Chat rooms are limited to Global and Indonesia; messages are normalized and bounded to 500 characters.
- Per-account send rate is serialized with an advisory lock and limited to four messages per ten seconds.
- A currently muted account cannot send; blocked authors are filtered from the blocker's message view.
- A user can report another user's undeleted message using an allowlisted reason; duplicate reports from the same reporter/message pair are rejected.
- Admin report review requires the `operator` role and can resolve, dismiss or remove a message, with an optional mute up to seven days.
- Administrative review actions write audit events. The admin API itself is protected by the server allowlist, roles, TOTP requirement and rate limit.

### Missing account-sanction lifecycle

The reviewed `server.js` and registered migrations do not contain a complete player ban/suspension/appeal workflow. In particular, no canonical player sanction record, ban history, expiry/review job, account-wide session revocation on sanction, appeal submission/state or appeal reviewer/decision audit flow was found.

Temporary chat mute is scoped to chat sending. It does not revoke sessions or block other online, wallet, save or matchmaking endpoints; it must not be presented as an account suspension.

### Required safe implementation path

- Separate warning, chat mute, feature restriction, temporary account suspension and permanent ban as distinct sanction types with scope, reason, evidence references, actor, start/expiry and review status.
- Centralize account-sanction enforcement in authenticated request/account policy so online, chat, wallet, cloud save and other protected services apply the right restriction consistently.
- Revoke active sessions on account-wide suspension/ban and prevent refresh-token rotation while a sanction is active.
- Provide ban history and a player appeal endpoint. Appeals require reason/evidence, status tracking, an independent reviewer and auditable outcomes.
- Require proportionate evidence and a human review path for permanent sanctions. Do not permanently ban on a single root/hooking/device signal.
- Test expiry, appeal, reviewer separation, session invalidation, account recovery, false-positive reversal and audit retention.

## 7. Existing migrations and release gates

The ordered migration runner currently registers migrations 001–055. The audit did not find a registered migration that establishes a full player ban/suspension/appeal domain. Migrations for Global Chat and Admin Security Alerts support chat reports/mutes and operational security incidents; those are not a substitute for player account sanctions.

The following release items remain open:

| Requirement | Current evidence | Status |
|---|---|---|
| Server-canonical team at matchmaking | stored league / All Rank roster, canonical builder and roster-size check | PARTIAL PASS |
| Live tactic/substitution validation | server validates and stores allowed events | PARTIAL PASS |
| Independent authoritative match result | result derived from matching client reports | **BLOCKED** |
| Server-signed match result | not present in current result flow | **BLOCKED** |
| Competitive save roster proof | route always supplies `serverVerifiedRoster: false` | **FAIL CLOSED / NOT COMPLETE** |
| Chat report/block/remove/mute | implemented with admin review and audit | PARTIAL PASS |
| Account ban/suspension and revocation | no complete player sanction lifecycle found | **NOT IMPLEMENTED / BLOCKED** |
| Player appeal workflow | no submission/review lifecycle found | **NOT IMPLEMENTED / BLOCKED** |

## 8. Test plan required before release

1. Two colluding clients submit the same fabricated result: it must not settle or affect standings.
2. A participant submits an impossible goal/player/card/save or a result for a match they do not own: reject without partial writes.
3. Duplicate, delayed, reordered and replayed events/results: idempotent and deterministic.
4. A stale or modified roster snapshot cannot enter matchmaking or create eligible competitive save status.
5. A muted user cannot send chat; a blocked author is hidden; reports can be reviewed and audited.
6. Account suspension revokes sessions and blocks all scoped endpoints; expiry restores access only when policy permits.
7. An appeal can be submitted, independently reviewed and audited; a reversed sanction restores access safely.
8. Existing completed and pending matches retain their historical settlement semantics through schema/API migration.

## 9. Final decision

**PHASE401: PARTIAL — RELEASE BLOCKER.** The source has roster canonicalization, event shape validation, two-party report consistency and useful chat moderation controls, but these do not meet the directive's full server-authority, anti-cheat, ban and appeal requirements. Competitive-save validation remains fail-closed until trusted server parsing exists.

No production enforcement, live player sanction, match settlement, database mutation or branch other than `keeyx-gptx` was changed in this audit. No client gameplay protocol was altered. The next implementation should begin with a versioned authoritative match-result design, followed by trusted competitive-save parsing and the account-sanction/appeal domain; each requires dedicated migrations, integration tests and explicit compatibility planning.
