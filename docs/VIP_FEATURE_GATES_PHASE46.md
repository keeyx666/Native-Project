# KeeyX Phase 46 — VIP Feature Gate Foundation

## What changed
- Added `NativeVipFeatureGate` as the shared fail-closed entry gate for modules explicitly classified as VIP-only.
- The gate accepts only a trusted `NativeVipAccessPolicy.EntitlementSource`; production wiring must use the server-verified `NativeVipSessionCoordinator` entitlement.
- Added a common `enter(...)` helper that blocks denied entry and calls a UI handler so the app can route users to the VIP information/purchase screen.
- Kept `.Xsave` import/export explicitly free and independent from VIP.
- Added JVM tests for free denial, verified VIP allowance, free save access, and missing entitlement source.

## Important source audit finding
The current Android app contains basic/free player, club, squad, transfer, contract, finance, save, and theme screens. It does not yet contain implemented advanced scouting, youth academy, custom competition creator, private online leagues, or VIP online tournament modules. Therefore Phase 46 does **not** falsely lock existing basic screens or add placeholder feature screens. There are currently no implemented VIP-only feature entry points to wire into this gate. Each such module must call `NativeVipFeatureGate.enter(...)` at its entry point when implemented.

## Security rules
- Never use `.Xsave` metadata, local preferences, UI state, or a client-supplied VIP flag as entitlement.
- Entitlement source must fail closed when the account is logged out, account changes, signature is invalid, or expiry is reached.
- Keep basic career, basic transfers/club management, save import/export, and other Free capabilities available without VIP.

## Verification limits
JUnit source tests were added. Full Gradle/JUnit execution and Android APK build were not run because this workspace does not include the Android Gradle toolchain/SDK. This phase does not claim production backend connectivity or release readiness.
