# Phase 12 — Managerial club offers (initial integration)

- Added `ClubCareerOffers` with a per-season persistent offer batch in `iml_manager_offers_v1`.
- Offer generation is gated on all of the user's league fixtures being played.
- The probability uses coach attribute average and league finish; the generated result is deterministic for the same season/team/performance and is persisted, so refreshing the screen cannot reroll it.
- The season summary displays either incoming club offers or a no-offer result.
- Offer candidates are drawn from clubs present in `iml_world_v1`, excluding the current club.

## Not complete yet

- Accepting an offer is not yet wired to a safe club-switch transaction. The squad ownership, club finance, contract, league-state, and season rollover relationships need to be migrated together before changing `summary.team`.
- Reject/stay controls and season rollover remain for the next phase.
- APK compilation/device regression was not run because Gradle is not installed in this environment.
