# KeeyX Phase 175 — FootyLogos Asset Manifest Integration

## Implemented
- Club artwork resolution now accepts an optional curated manifest keyed by the stable save club ID (`club_<id>`).
- Explicit artwork references already present on a club record take precedence over the manifest.
- Manifest entries are restricted to relative packaged image paths; traversal paths and remote URLs are rejected.
- Added an empty manifest template at `app/src/main/assets/club-logos/manifest.json`.
- Existing save data and `.Xsave` serialization are not modified.
- Added unit tests for ID mapping, precedence, and unsafe path rejection.

## FootyLogos source review
FootyLogos lists club crests as transparent PNG and, where available, SVG, and offers ZIP collections by competition/season. Its rights guidance states that club/competition marks remain owned by their respective rights holders and that download availability does not grant a licence. Therefore this phase does **not** bulk-copy third-party crests into the APK or claim commercial-use permission. FootyLogos is recorded as a reference source; actual files must be added only after the intended use is authorized and club IDs are verified.

Reference: https://www.footylogos.com/logos?type=club
Packs: https://www.footylogos.com/packs
Rights: https://www.footylogos.com/logo-usage-right

## Not claimed
- No actual club crest collection is bundled in this phase; the manifest mapping is intentionally empty.
- No Gradle/JUnit execution or Android device rendering was performed in this environment.
- This is manifest/resolver integration, not proof of full visual rollout across every club screen.
