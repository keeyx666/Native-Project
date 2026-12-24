# PHASE367 — PESDB Mapping Curation Batch 3 and Data Pack 0.3.0

Date: 2026-12-24
Branch: `KeeyX-Update`
Base: `fa3ddaac0630c1e775a5fabefec1451f6861e799`

## Scope

Add the next ten PESDB card identity mappings after validating the canonical PESDB page titles and exact page IDs against the current save roster and player-name table.

## Newly curated mappings

| Player | Game player ID / PESDB card ID | Roster serial | PESDB canonical page |
|---|---:|---:|---|
| Tony Adams | 88032334054195 | 908818 | https://pesdb.net/efootball/players/tony-adams-88032334054195 |
| Dimitar Berbatov | 88032334054686 | 907697 | https://pesdb.net/efootball/players/dimitar-berbatov-88032334054686 |
| Bojan Krkić | 88032334090141 | 909597 | https://pesdb.net/efootball/players/bojan-krkic-88032334090141 |
| Ludovic Giuly | 88032334187967 | 909564 | https://pesdb.net/efootball/players/ludovic-giuly-88032334187967 |
| Denis Law | 88032334188021 | 908045 | https://pesdb.net/efootball/players/denis-law-88032334188021 |
| Vítor Baía | 88032334188027 | 910446 | https://pesdb.net/efootball/players/vitor-baia-88032334188027 |
| Uli Hoeneß | 88032334201401 | 911902 | https://pesdb.net/efootball/players/uli-hoeness-88032334201401 |
| Gilberto Silva | 88033139494394 | 908556 | https://pesdb.net/efootball/players/gilberto-silva-88033139494394 |
| Oguro Masashi | 88033407795214 | 912123 | https://pesdb.net/efootball/players/oguro-masashi-88033407795214 |
| Zé Roberto | 88033407796838 | 911859 | https://pesdb.net/efootball/players/ze-roberto-88033407796838 |

The opened canonical PESDB titles identify these names and their Epic card context. Each page URL's final numeric ID matches the recorded card ID. Every new game-player ID + serial pair exists exactly in the save roster, and each name matches `player_names.tsv`.

## Dataset and release

- Total curated mappings in `data/pesdb/mappings.csv`: 30.
- Dataset version advanced from `0.2.0` to `0.3.0`; schema remains 1.
- No photos or model assets are introduced by this batch.
- GitHub Actions must validate the complete roster crosswalk and build the ZIP before publishing `pesdb-data-v0.3.0`.

## Boundary

The mappings provide PESDB card identity references for roster/photo resolution. They do not prove PES18 3D body, GLB, skeleton, skin-weight, face-rig or material compatibility.

## Validation

- Existing plus new mappings: 30 rows.
- Internal ID + serial pairs are unique.
- PESDB card IDs are unique.
- Ten added rows pass exact roster-pair and player-name cross-checks.
- Final publication depends on the normal Release Data Pack workflow result.
