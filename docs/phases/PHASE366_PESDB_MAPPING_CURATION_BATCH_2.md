# PHASE366 — PESDB Mapping Curation Batch 2 and Data Pack 0.2.0

Date: 2026-12-24
Branch: `KeeyX-Update`
Base: `4810b7e73d18383fb5e9c30c13d457b5c1c60f29`

## Scope

Add ten PESDB identities only after checking the canonical PESDB player page, its visible player name/card title, the exact page ID, and the local roster identity pair. Prepare the next independent PESDB Data Pack version; no Android APK rebuild is required for a data-only release.

## Newly curated mappings

| Player | Game player ID / PESDB card ID | Roster serial | PESDB canonical page |
|---|---:|---:|---|
| Gaizka Mendieta | 88030455139768 | 909804 | https://pesdb.net/efootball/players/gaizka-mendieta-88030455139768 |
| Iván Zamorano | 88030455139794 | 909263 | https://pesdb.net/efootball/players/ivan-zamorano-88030455139794 |
| Luis García | 88030455139856 | 909409 | https://pesdb.net/efootball/players/luis-garcia-88030455139856 |
| Freddie Ljungberg | 88030455139858 | 908288 | https://pesdb.net/efootball/players/freddie-ljungberg-88030455139858 |
| Evair | 88030455171056 | 910561 | https://pesdb.net/efootball/players/evair-88030455171056 |
| Denílson | 88030723575304 | 914747 | https://pesdb.net/efootball/players/denilson-88030723575304 |
| Maurizio Ganz | 88030992043285 | 910541 | https://pesdb.net/efootball/players/maurizio-ganz-88030992043285 |
| Chanathip Songkrasin | 88032065675019 | 912817 | https://pesdb.net/efootball/players/chanathip-songkrasin-88032065675019 |
| Diego Maradona | 88032065752559 | 915014 | https://pesdb.net/efootball/players/diego-maradona-88032065752559 |
| Robert Pirès | 88032065752589 | 908319 | https://pesdb.net/efootball/players/robert-pires-88032065752589 |

The canonical PESDB page titles identify the player and the card context (Epic plus club/season or national-team edition). Each page URL ends with the same numeric card ID recorded in the mapping row. The exact ID + serial pairs exist in the checked-in squad registry, and each displayed name matches `player_names.tsv`.

## Dataset and release

- Total curated mappings in `data/pesdb/mappings.csv`: 20.
- Dataset version advanced from `0.1.0` to `0.2.0`; schema remains 1.
- Mapping rows are sorted by numeric game-player ID and serial.
- No photo payloads are added in this batch; the Data Pack remains valid with mappings and manifest only.
- The normal `PESDB Release Data Pack` workflow must validate the crosswalk and generator tests before it publishes `pesdb-data-v0.2.0`.

## Important boundary

These are PESDB eFootball card identity links for roster/photo resolution. This does not claim that any player has a verified PES18 3D body, GLB, skeleton, skin weights, face rig, or material assignment. The PES18 model production gate remains separate and unchanged.

## Validation

- Pre-commit source check: 20 rows, unique game-player ID + serial pairs, unique PESDB card IDs.
- New rows: ten exact roster pair matches and ten player-name TSV matches.
- Canonical PESDB pages were opened and their displayed player/card titles matched the candidate names.
- The Release Data Pack workflow is the final automated gate for ZIP generation and publication; its result must be read after this commit.
