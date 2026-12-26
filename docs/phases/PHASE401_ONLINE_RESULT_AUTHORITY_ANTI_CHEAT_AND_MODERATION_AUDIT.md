# PHASE401 — Online Result Authority, Anti-Cheat and Moderation Coverage Audit

**Tanggal audit:** 26 Desember 2026 (Asia/Jakarta)  
**Repository:** `keeyx666/Native-Project`  
**Branch:** `keeyx-gptx`  
**Status:** **PARTIAL — RELEASE BLOCKER**  
**Audit type:** source, engine-parity, migration and CI review; no production enforcement or live match records changed.

## Implementation update — 26 December 2026, Gptx

**Implementation status:** both Live and non-Live online result paths now use deterministic server-owned simulations. PHASE401 remains PARTIAL because device E2E, competitive-save verification, and account-level sanctions/appeals remain open.

### Live Match (`m.live=true`)

- The result endpoint reads the locked match row, its canonical 11+13 home/away snapshots, server-generated nonce seed and ordered `online_live_events`.
- `backend/src/online-live-engine.mjs` replays the 90-minute Live engine `keeyx-live-poisson-v1`. The endpoint ignores client-authored goals/cards/saves and derives the report from server-generated goals.
- The engine validates roster uniqueness, event ordering, minute/side, tactics and substitutions against the server-owned bench and current field state.
- The server-generated report feeds the existing statistics, GM reward, league and All Rank settlement transaction. The result is persisted in `online_match_results` by migration `056_online_match_server_results.sql`.
- Android Live Match calls `reportLive()` without a goals array and displays only the verified server receipt as authoritative.

### Non-Live matchmaking (`m.live=false`)

- The result endpoint now uses `backend/src/online-match-engine.mjs` and `keeyx-poisson-v1`, a separate server port of Android `LocalMatch` / `MatchEngine`, `Tactics` and `Stamina`.
- It replays from the locked server roster/nonce snapshot, neutral server-side player profiles, formation/style and canonical substitution plan. Client-authored goals/cards/saves are ignored; there is no longer a pairwise `sameReport()` settlement.
- Android All Rank and Online League call `reportServerResult()` without sending local goals. `applyServerResultReceipt()` validates score, per-side goal counts, minute ordering, scorer/assist identities, roster membership and seed; it replaces the local result with the server result before displaying the final match.
- Android `LocalMatch` now accepts and simulates all 13 canonical substitutes (matching the server 11+13 roster contract). Server roster sanitization and the non-Live engine require substitutions to come from the original starting XI, matching `LocalMatch.tacticsOf()`.
- Backend and Android golden vector for this mode: seed `6622148385680841576`, xG home `1.532124576198`, away `1.187291993088`, score 1–2, with three exact scorer/assist/minute events. Native CI runs the same fixture through the actual Java `LocalMatch.resolve()` / `MatchEngine.play()` implementation and verifies that the 13th canonical substitute is available to the simulator.
- The first authenticated participant to request finalization triggers the deterministic server settlement once; subsequent requests verify and return the same stored receipt. Historical/completed matches are not re-settled.

### Shared result integrity and key rotation

- Both modes store the same versioned HMAC-SHA256 attestation, bound to match ID, engine version, seed, team-snapshot hash, event-log hash, result and signature key ID.
- Signing uses the independent server-only `ONLINE_RESULT_HMAC_KEYRING` and `ONLINE_RESULT_HMAC_ACTIVE_KEY_ID`, not `OTP_HMAC_SECRET`. Keep prior key IDs in the keyring while historical receipts need verification. The key ID must match both the database row and the signed canonical payload.
- Finalization fails closed when no active result key is configured. Completed retries verify the stored attestation with the key ID recorded on the row; no duplicate settlement is performed.

### Latest verification evidence

- **Backend tests — SUCCESS:** run `51963670958`; Node test suite includes Live/non-Live golden replay, roster/event forgery rejection, keyring rotation/parser tests and cross-layer contracts.
- **PostgreSQL 16 clean-install — SUCCESS:** same run `51963670958`; the complete migration chain through `056_online_match_server_results.sql` applied to an empty database.
- **Native unit tests — SUCCESS:** run `51963670978`. Repository hygiene, JVM tests (including the actual Java non-Live golden vector), PESDB tooling, Debug APK compile, cloud Xsave validation, backend syntax and All Rank contract tests all passed.
- **Isolated capacity staging:** run `51963670962` is in progress. It uses disposable PostgreSQL 16 and localhost SMTP sink; do not claim a new capacity PASS until both pool profiles and all gates finish.
- **Physical-device/two-authenticated-device Live and non-Live E2E:** NOT TESTED. Source and CI evidence does not prove two-device clocks, real network reconnects, result display or settlement under real sessions.

### Remaining PHASE401 release blockers

1. Complete the current isolated capacity run for the combined server-authoritative Live + non-Live code; investigate any failed gate.
2. Execute authenticated two-device E2E for both Live and non-Live against a test deployment with a configured persistent result keyring; do not deploy to Production for this test.
3. Competitive-save remains fail-closed because `serverVerifiedRoster=false`; trusted Xsave parsing, roster identity and editor-lineage verification remain incomplete.
4. Chat report/block/remove/mute exists, but full account warning/restriction/suspension/ban, session revocation, ban history, independent review and player appeal are not implemented.
5. The HMAC receipt is an internal server attestation; clients do not independently verify it offline. The server remains authoritative and HTTPS delivery is required.

**Current decision:** Live and non-Live result authority are implemented at source level and have backend test + migration coverage; Native/device E2E and current capacity rerun remain pending. Competitive-save is FAIL-CLOSED / NOT COMPLETE. Account sanctions/appeals are NOT IMPLEMENTED. PHASE401 remains **PARTIAL / RELEASE BLOCKER** and KeeyX remains **NOT READY FOR RELEASE**.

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
