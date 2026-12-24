# PHASE365 — PESDB Release Pack Roster Cross-Validation and Asset URL Hardening

Date: 2026-12-24
Branch: `KeeyX-Update`
Base: `f2c7c50e84f460e3e23e8be718640af1d10163ed`

## Scope

This phase hardens the already-existing PESDB Release Data Pack pipeline. It does not change the Android package ID, the release schema, the current dataset version, or the existing published release.

## Changes

- The release generator can cross-check every mapping's exact `game_player_id + game_player_serial` pair against `squad_registry.json`.
- The generator compares each mapped player name with `player_names.tsv`, normalizing Unicode NFC, whitespace and case. A non-empty roster name must also agree.
- The CLI defaults to the checked-in roster and player-name assets, so the GitHub Release workflow automatically applies the crosswalk gate without extra workflow inputs.
- Candidate, missing, duplicated, ambiguous or mismatched identities fail closed before ZIP creation.
- The Android release catalog validates the exact GitHub release asset path for the repository, tag and canonical ZIP filename. HTTP, query/fragment-bearing URLs, wrong repository, wrong tag and other asset names are rejected.
- New tests cover correct crosswalks, wrong serials, name mismatches, checked-in production data and release-asset URL spoofing.

## Existing dataset status

The currently published `pesdb-data-v0.1.0` remains unchanged. Its ten mappings are checked against the exact roster ID + serial pair and the player-name TSV. The release-pack generator's added crosswalk check is a consistency gate; it does not replace the curator's direct PESDB page inspection and evidence.

The 551 shared IDs between the name table and roster remain candidate records only. They are not bulk-promoted to verified mappings by this phase.

## Validation boundaries

- CI must pass the Python pack tests, native JVM tests and debug APK compilation for this commit.
- This phase does not claim a physical-device download/install test.
- No new PESDB player identity is introduced and no dataset release version is changed.
- No PES18 model asset, skeleton, material or 3D editor preview is changed.
