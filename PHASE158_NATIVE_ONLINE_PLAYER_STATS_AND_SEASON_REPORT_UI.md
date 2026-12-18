# Phase 158 — Native Online Player Stats & Season Report UI

## Implemented
- Expanded the native online leaderboard row model to parse appearances, clean sheets, yellow/red cards, and goalkeeper saves from the API.
- Added leaderboard entry points for appearances, clean sheets, saves, yellow cards, and red cards alongside goals, assists, and rating.
- Added appearances and clean sheets to the leaderboard rows; player rows continue to open the native player profile.
- Expanded the native player profile dialog with appearances, clean sheets, yellow/red cards, and goalkeeper saves, retaining rating, per-match rates, and club-season history.
- Added an authenticated API client method for GET /v1/online/leagues/stats?season_id=...
- Added a season-report action to the leaderboard's season filter. The report shows the member's final placement/reward, top scorers, club summary, and final standings.

## Data and behavior boundaries
- The season report is available only for a season the signed-in account belongs to and after the server has issued that account's season award.
- Stats remain server-verified; no values are fabricated in the Android client.
- No .Xsave or offline Master League data is modified.

## Validation status
- GitHub source updates were saved on feature/ml-index-ui.
- Backend and Android UI changes have not yet been built together.
- No Android Gradle build, device test, live API test, or successful CI run is confirmed in this environment.
