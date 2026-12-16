# Phase 174 — Club ID Asset Resolver

## Scope
- Added `ClubAssetResolver`, a read-only helper that derives a stable `club_<id>` manifest key.
- Reads only explicit artwork references present on the club record (`logo`, `logo_url`, `crest`, `badge`, `emblem`, `image`).
- Accepts HTTP(S), SAF content URIs, Android resource URIs, and simple image asset paths; rejects script/data-like references.
- Provides neutral text initials when no explicit artwork is available. It does not fabricate or infer club crests from names.
- Does not write to `.Xsave`, alter club IDs, or change player/club/league data.
- Added JVM tests for explicit reference resolution, missing-art fallback, unsafe references, and invalid IDs.

## Asset availability finding
The Phase 173 source archive contains no verified club crest collection or club-ID-to-crest manifest. Therefore this phase establishes a safe ID-based resolution contract, but does not bundle fictional logos or claim that all club crests are present. A verified asset pack can later populate a manifest keyed by `club_<id>`.

## Validation
- Source-level checks and archive integrity checks are performed during packaging.
- Gradle/JUnit and Android device rendering are not claimed unless run in the project's configured CI/device environment.
