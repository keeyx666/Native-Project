# PHASE355 — Dynamic Online League Scaling

Status: DESIGN APPROVED — NOT IMPLEMENTED
Target branch: `KeeyX-Update`
Scope: architecture and product rules for scaling Online League as registered clubs grow. This phase does not alter production matchmaking, fixtures, GM balances, or season state.

## Objective
Allow Online League capacity to grow without manual league resets or player-created rooms. The system creates and retires league groups through deterministic server-side placement while keeping an active season stable.

## Product rules

1. **Server-managed placement.** Clubs are assigned by the server. Players cannot choose a division or group to seek weaker opponents.
2. **Elastic group count.** The number of groups grows with eligible registered clubs. A group size of 20 clubs is the initial planning target, not a hard-coded global limit. Keep capacity and creation thresholds configurable.
3. **Avoid premature empty groups.** Create a new group only when current eligible groups reach the configured allocation threshold. Do not create a large number of mostly empty groups.
4. **Stable season membership.** Once a season's fixtures are published, do not move clubs between groups mid-season. New eligible clubs enter the next available season intake.
5. **Season-boundary movement.** Promotion, relegation, and group reassignment happen only when a season closes and the next season is being assembled.
6. **Fair placement.** Use division eligibility and prior-season sporting results. Define deterministic tie-breakers and persist the placement reason so support staff can audit it. Never use VIP status, wallet balance, stake history, or paid cosmetics as placement inputs.
7. **No user-created leagues.** The league remains system-managed with automatic registration and placement.

## Existing rules to preserve

- A season lasts 14 days.
- Scheduled league matches remain at 09:00, 16:00, and 19:00 WIB, subject to the existing fixture calendar.
- Existing Champions League and UEFA competition structures remain separate competitions; scaling domestic groups must not silently change their qualification rules.
- Online League roster and match eligibility remain server-authoritative and independent of offline `.Xsave` data.
- Existing Online League season fee and match rewards remain unchanged. All Rank stakes and settlement remain separate from scheduled league fixtures.
- Do not change current division, promotion/relegation, roster-lock, or competition rules without a separately approved migration/specification.

## Proposed service architecture

- **PostgreSQL as source of truth:** season, division, group, club membership, fixture, placement decision, and capacity configuration are persisted.
- **Season allocator:** an idempotent job assembles the next season's groups from a frozen eligibility snapshot. Re-running it must not duplicate memberships or fixtures.
- **Fixture generator:** creates the full schedule only after group membership is frozen; enforce unique club/round slots and the existing daily time windows.
- **Match workers:** process match simulations independently from API request workers. Jobs need idempotency keys, bounded retries, and a terminal failure state.
- **Read cache:** standings and public club summaries may be cached, but database state remains authoritative.
- **Horizontal scaling:** API instances remain stateless; worker concurrency is controlled through database-backed claiming/leases or a durable queue. Avoid running duplicate season allocators.
- **Workload isolation:** Global Chat traffic must not consume match-worker capacity. Chat, fixture generation, and match simulation should have separate limits and operational metrics.
- **Regional readiness:** store canonical timestamps and an explicit league timezone policy; display the existing WIB schedule consistently. Do not introduce regional schedule variants in this phase.

## Allocation algorithm — implementation outline

1. Freeze the eligible-club snapshot for the upcoming season.
2. Determine each club's eligible division from persisted season results and current division rules.
3. Sort clubs deterministically using sporting placement criteria and documented tie-breakers.
4. Fill groups up to configured capacity/threshold; create additional groups only as required.
5. Persist group membership and an auditable placement reason for every club.
6. Generate fixtures from the frozen group membership and validate schedule constraints.
7. Publish the season atomically only after all groups and fixtures pass validation.
8. Keep the previous season read-only for history and dispute review.

The exact allocation thresholds, group balancing policy, promotion/relegation counts, and Champions League/UEFA qualification mapping must be read from the current backend implementation before coding; this document does not invent replacements for those rules.

## Required safeguards

- Unique constraints for one active membership per club per season and one fixture per scheduled slot.
- Transactional/atomic season publication; failed allocation must leave the prior active season intact.
- Idempotency for allocator and fixture-generation jobs.
- No mid-season membership mutation after fixtures are published.
- Audit log for eligibility, group assignment, promotion/relegation, and administrative corrections.
- Capacity and queue metrics, worker lag, fixture-generation duration, match completion rate, and failed-job alerts.
- Load tests for concurrent registration, season rollover, fixture creation, and match result processing.

## Delivery sequence

1. Audit existing league schema, division rules, fixture generator, and season rollover.
2. Write migration plan and pure allocator tests against actual current rules.
3. Implement idempotent allocator behind a disabled feature flag.
4. Add fixture-generation validation and rollback tests.
5. Run PostgreSQL clean-install/migration tests and backend suite.
6. Load-test a range of club counts and verify stable season publication.
7. Enable gradually only after CI and staging checks pass.

## Acceptance criteria

- Group count scales with eligible club count without creating unnecessary empty groups.
- Every eligible club receives exactly one valid group membership for the season.
- No club is moved after that season's fixtures are published.
- Promotion/relegation and qualification match current documented rules.
- Fixture slots preserve the existing 14-day / three-times-daily WIB schedule.
- Allocator and fixture generation are safe to retry and cannot publish duplicate records.
- All Rank and Global Chat remain isolated from scheduled league settlement and match-worker capacity.
- Backend tests, clean PostgreSQL migration tests, concurrency/load tests, and staging verification pass.

## Explicitly not included

- Changing the 14-day season length or match times.
- Changing Online League fees, GM rewards, or All Rank stake/payout rules.
- User-created leagues or manual group selection.
- Mid-season reshuffling.
- New qualification/promotion/relegation rules not confirmed by source audit.
- Production deployment or enabling the feature flag.
