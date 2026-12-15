# KeeyX VIP backend integration boundary — Phase 22

## Implemented in this phase
- Added `NativeVipEntitlement`, a fail-closed adapter for account VIP entitlements.
- A response is accepted only for the currently signed-in account, only while unexpired, only when active, and only after a supplied signature verifier approves it.
- Expiration is checked again whenever VIP access is queried; logout/account switch clears the local entitlement.
- Added JVM tests for valid entitlement, account mismatch, invalid signature, inactive VIP, expiry, and logout.
- `.Xsave` is not read by this entitlement path and cannot grant VIP.

## Backend work still required
This project has no account service URL, authentication implementation, server public key, or payment verification endpoint configured. Therefore this phase does **not** claim a live backend connection. Before production, implement an authenticated HTTPS API adapter and a real asymmetric signature verifier using a public key pinned in the app. The server must derive entitlement from verified account/payment records, not client-supplied flags. Never ship a verifier that always returns `true`.

## Required server contract
The authenticated endpoint should return account ID, active/inactive state, expiry epoch seconds, and a detached signature over a canonical representation of those fields. The server must verify payment/webhook state before issuing active entitlements. Client requests must not be able to set VIP status or expiry.

## Operational behavior
- No valid signed response: VIP stays locked (fail closed).
- Expired response: VIP locks on the next access check.
- Logout/account switch: clear the cached in-memory entitlement and fetch for the new account.
- Offline access: do not extend VIP locally. Any future offline grace period must be explicitly designed and cryptographically bounded by a server-issued expiry.
