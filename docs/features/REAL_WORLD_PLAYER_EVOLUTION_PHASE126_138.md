# KeeyX — Real-World Player Evolution (Phases 126–138)

## Scope approved
- World-player identity, club, transfer, position, shirt number, match statistics, OVR and attributes sourced from a verified data provider.
- Rating evolution is derived from sourced match/performance data; no invented player identity or ratings.
- Automatic scheduled sync plus a manual **Update Now** action.
- Offline mode serves the last successful cached snapshot and exposes its last-updated timestamp.
- Versioned backups, rating history and rollback.
- Stable identity is provider + provider player ID. Names are display/search fields only.
- `.Xsave` compatibility is mandatory, but world-database refresh must not silently rewrite the active career save.

## Implemented in this phase package
`WorldPlayerDatabase.java` is an isolated JSON cache foundation. It validates provider identity, OVR and numeric attributes; upserts provider snapshots; preserves previous rating snapshots; and supports a guarded per-player rollback. It is intentionally not connected to the career save or UI yet.

## Phases
| Phase | Deliverable | State |
|---|---|---|
| 126 | World player database and identity keys | Foundation class added; provider feed pending |
| 127 | Transfer and club synchronization | Not implemented |
| 128 | OVR and attribute update pipeline | Data model validation only |
| 129 | Identity matching and duplicate protection | Provider-scoped stable key in foundation; cross-provider mapping pending |
| 130 | Scheduled and manual synchronization | Not implemented |
| 131 | Offline cache, backup and recovery | Snapshot history foundation; durable backup integration pending |
| 132 | `.Xsave` compatibility | Contract required; integration and regression pending |
| 133 | OVR evolution engine | Not implemented; requires documented methodology and data rights |
| 134 | Attribute evolution | Not implemented |
| 135 | Match-performance analysis | Not implemented |
| 136 | Potential and development model | Not implemented |
| 137 | Automatic rating synchronization | Not implemented |
| 138 | Historical ratings and rollback | In-memory JSON history/rollback foundation; persistence and UI pending |

## Provider and legal/data constraints
No provider endpoint, API key, data license, rate limit, or permitted redistribution terms were present in the inspected project configuration. Therefore this package does not fabricate a live feed or claim real-time updates. Production sync must be implemented against a provider whose contract explicitly permits the intended use. Keep credentials on a trusted backend; do not embed private API keys in the APK.

## Safety and data integrity rules
1. World-data sync writes only to the separate world cache.
2. Applying world updates to an existing career save is a separate, explicit user action and must create a backup first.
3. Match players by stable provider IDs and reviewed crosswalks, never by name alone.
4. Reject incomplete, stale, malformed, or unlicensed updates; retain the last known-good cache.
5. Record provider, source timestamp, retrieval timestamp, and methodology/version for each rating.
6. Never overwrite user-edited career attributes without explicit consent.

## Verification status
Static source inspection only. Gradle/Android SDK and a connected device were not available during this work; compilation, unit tests, live-provider integration, persistence, rollback and `.Xsave` regression have not been verified. This is a foundation package, not a completed real-time feature or final APK.
