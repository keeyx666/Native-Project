# KeeyX Phase 30 — Authenticated API integration

## Implemented
- Added `NativeGuardedVipEntitlementFetcher` as the concrete adapter between `NativeAuthenticatedRequestGuard` and `NativeVipApiClient`.
- The adapter obtains its bearer token from the guard, not from the caller-provided token argument.
- The guard refreshes credentials through `NativeAccountTokenLifecycle` when needed and fails closed when the account session is missing, invalid, or cannot be refreshed.
- The adapter is HTTPS-only and returns no entitlement response when the guard cannot produce a valid credential.
- Added JVM tests for ignoring caller-supplied tokens and refusing requests without an authenticated session.

## Integration boundary
The adapter implements `NativeVipSessionCoordinator.EntitlementFetcher`, so application composition can pass it directly to the VIP session coordinator. It is not yet instantiated by `MainActivity` or another production application entry point. No production API hostname, public verification key, authentication provider, or backend deployment is configured.

## Not implemented / release blockers
- Generic protected account/profile/payment/cloud-save APIs are not wired; this phase connects the existing VIP entitlement endpoint only.
- Account login UI and Google/email provider SDK integration remain incomplete.
- Backend endpoints, database, token issuance/rotation/revocation, VIP signing key management, and payment verification must exist server-side.
- Android Gradle build, lint, instrumentation, release signing, and device tests have not been run in this environment.

## Security notes
- Never place a backend private key or payment secret in the APK.
- Invoke this adapter on a background executor; it performs synchronous network I/O through the VIP client.
- Keep entitlement fail-closed. A local save file must never grant VIP.
