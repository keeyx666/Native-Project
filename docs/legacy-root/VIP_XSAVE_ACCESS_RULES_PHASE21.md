# KeeyX VIP and .Xsave Access Rules — Phase 21

## Product rule
- `.Xsave` may be imported, exported, and edited externally.
- Import/export of a valid career save is not itself a VIP feature.
- A save file cannot grant, extend, or simulate VIP status.
- VIP-only features remain locked unless the user's KeeyX account has an active, verified VIP entitlement.
- Invalid or unauthorized VIP-related save changes must not unlock premium functionality.
- Official online/PvP outcomes and entitlements are validated by the server, not trusted from local save data.

## Native implementation
`NativeVipAccessPolicy` centralizes feature checks. Callers pass a `Feature` and receive `VIP_REQUIRED` or an allowed decision. The entitlement source must be backed by authenticated server verification (or a cryptographically verified entitlement cache). Never implement it by reading a `vip` flag, expiry, receipt, or role from `.Xsave`.

The current project does not yet contain a connected account/VIP verification backend. Therefore this phase adds the policy boundary and JVM tests, not a claim that production VIP verification or payment is complete. Until the backend is connected, callers must not supply a hard-coded `true` entitlement source in a release build.

## Feature classification
The policy includes keys for advanced player/club editing, custom database/mods, advanced scouting/tactics, youth academy, custom competitions, and online VIP features. The product owner must finalize the exact Free/VIP feature matrix before wiring each UI action to a key. Basic career/save access must not be accidentally gated.
