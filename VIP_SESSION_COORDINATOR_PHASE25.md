# KeeyX VIP Session Coordinator — Phase 25

## Scope
Adds a small account-bound coordinator between the authenticated account/session layer and the Phase 24 VIP entitlement API/verifier.

## Behavior
- Requests a short-lived access token from an injected session provider; this class never stores or logs tokens.
- Clears any previous entitlement before each refresh (fail-closed).
- Accepts only a signed entitlement for the account ID captured before the request.
- Rechecks the current account after the request to prevent account-switch races.
- Automatically invalidates VIP when the current account changes or the signed expiry is reached.
- Exposes `clear()` for logout.

## Integration boundary / release blockers
- No login provider, token storage, production API hostname, or production public key is configured here.
- The application must supply a real authenticated `SessionSource`, `NativeVipApiClient`-backed `EntitlementFetcher`, and pinned production public key.
- Call `clear()` on logout and call `refresh()` after login/account switch and on app resume as appropriate.
- Premium feature entry points still need to call `NativeVipAccessPolicy` with this coordinator as the entitlement source.
- Do not ship with mock token providers, test keys, or a permissive verifier.

## Tests added
- Valid entitlement bound to current account.
- Missing token fails closed without a network fetch.
- Account switch during request does not grant VIP.
- Logout clears entitlement.

Tests are authored but must be run in the project CI/Android build environment before release.
