# Phase 179 — Fail-Closed Competitive Validation

## Changes
- Competitive validation no longer treats a client-supplied SHA-256 digest as proof of save authenticity.
- The policy requires an explicit `serverVerifiedRoster` trust signal before it can return eligible.
- The HTTP endpoint currently passes `serverVerifiedRoster: false`, so it cannot grant competitive eligibility until a trusted server-side save parser/verifier is implemented and connected.
- Added the `server_verification_unavailable` audit reason and migration 015.
- Fixed the migration runner to apply migrations 014 and 015; previously it stopped at 013, so the validation-event table was not guaranteed to exist on a fresh database.
- Existing offline `.Xsave` files are not modified.

## Security boundary
This phase intentionally disables positive competitive approval rather than accepting a forged or misleading client digest. A future phase must parse or cryptographically verify the actual submitted save on the server, validate account ownership and career progression rules, and only then set `serverVerifiedRoster: true` from trusted server code. Static roster equality alone is not suitable for career saves whose players legitimately evolve or transfer.

## Validation
Node policy tests cover fail-closed behavior and the trusted-verifier gate. Database migrations are included but are not applied to a hosted database here. No APK build, deployment, or device test is claimed.
