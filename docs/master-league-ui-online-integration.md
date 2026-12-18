# KeeyX Master League UI and Online Integration Baseline

Status: implementation plan / acceptance contract. This document does not claim that the UI integration is complete.

## Source of truth

- Reference: the 36 screenshots in the user-provided `ml.zip`.
- Native app: `KxMasterLeague.java`, `KxMlPages.java`, `GameScreens.java`, and the existing career/save repository.
- Theme: always use the active KeeyX theme tokens. The reference's red/black colors are layout references, not a forced palette.
- Preserve all existing Master League data and actions. Do not replace or fork the career save.

## Screenshot map

The screenshot order is the order in `ml.zip` (36 images). The UI work should map these into native pages as follows:

| Screenshot | Native page / responsibility |
|---|---|
| 01 | Master League entry / career mode landing |
| 02 | Club selection grid |
| 03 | League and competition setup |
| 04 | Club dashboard: crest, club identity, season status and key actions |
| 05 | Squad roster table |
| 06 | Club/season performance dashboard and trend panels |
| 07-08 | Player profile and player-card detail |
| 09-10 | Player roster / player management lists |
| 11 | Transfer activity / incoming and outgoing player cards |
| 12-14 | Club finance, wage and financial breakdown views |
| 15-16 | Career account / club budget summary panels |
| 17 | Training and player development list |
| 18 | Courses / manager development |
| 19 | Matchday or squad selection view |
| 20 | League standings |
| 21 | Match schedule and results |
| 22-23 | Player and team statistics tables |
| 24 | Continental competition standings |
| 25 | Tactical board / player position assignment |
| 26 | Match preparation / match report panels |
| 27 | Club management overview panels |
| 28 | Formation board with pitch and player markers |
| 29-30 | Squad and reserve player tables |
| 31 | Trophy room and season honours |
| 32-33 | Player attribute/rating analytics |
| 34 | Player position map |
| 35 | Player skills |
| 36 | Player play style |

### Layout rules

- Desktop-like landscape views should use a two-pane composition where the reference does: main content on the left/center and contextual roster/details on the right.
- Formation screens must prioritize the pitch and player markers, with selectable roster/reserve rows beside it; do not replace this with a generic list.
- Player detail must keep separate Overview, Rating, Position, Skills, and Style sections while preserving edit/download/rotate actions.
- Standings, schedule, statistics, Europe, history, finance and development remain connected to the same career and season data.
- In portrait, stack panes without dropping fields or actions; horizontal tabs may scroll.
- All surfaces, selected tabs, chips, dialogs, charts and dropdowns derive colors from the active KeeyX theme.

## Online League rules

1. Online League is a KeeyX-managed system. Players register their Master League club; they do not create leagues, invite codes or divisions.
2. The roster source is the active Master League squad.
3. The server must canonicalize every submitted player against the active server-side competitive player baseline. Client-supplied attributes, ratings, skills or an "unedited" boolean are never authoritative.
4. Any player whose competitive identity cannot be matched to the canonical baseline must be rejected from registration.
5. Any edited player must not gain an advantage online. Use only the canonical baseline player data in the online roster snapshot; never copy manually boosted Master League attributes into Online League.
6. Keep Master League career progression and edited career data local to that career. Online League must use its own immutable normalized roster snapshot.
7. Online registration, standings, fixtures, movements and statistics are account-authenticated and scoped to league membership.
8. The UI must clearly show validation status and a rejection reason; it must not silently accept a roster when the canonical baseline is missing.

## Existing backend surface found during audit

- `POST /v1/online/leagues/register` registers a club into a system-managed league.
- `GET /v1/online/leagues/mine` lists the signed-in account's leagues.
- `GET /v1/online/leagues/fixtures?season_id=...` returns fixtures.
- `GET /v1/online/leagues/standings?season_id=...` returns standings.
- `GET /v1/online/leagues/movements?season_id=...` returns promotion/relegation movements.
- `GET /v1/online/leagues/stats` returns account totals/history.
- `POST /v1/competitive/save/validate` records competitive-save validation.

The inspected registration handler calls `onlineCanonicalRoster`, which loads the active server-side competitive player baseline and passes it to `normalizeMasterLeagueRosterForOnline`. Registration is rejected when that normalization reports ineligible; the persisted roster snapshot is the normalized roster. This is the correct trust boundary to preserve and test.

## Required completion checks

- Add a native Online tab/page inside Master League, using the existing authenticated account/session client.
- Wire register, my-leagues, standings, fixtures, movements and statistics to the endpoints above.
- Send only the selected Master League roster identity and club name; server derives canonical player data.
- Add backend tests for edited attributes, edited skills, unknown player IDs, missing baseline, stale roster versions, duplicate registration and normalized snapshot persistence.
- Add Android tests for signed-out state, loading/error/empty states, registration success, membership refresh and theme/orientation layouts.
- Run backend tests, Android unit tests and debug APK assembly. Do not call this complete until all three pass.

## Explicitly not in scope

- Do not change or erase Master League save data to make an account eligible.
- Do not add player-created leagues or invite codes.
- Do not treat client-side hashes or client flags as proof that a roster is unedited.
- Do not merge the existing pull request as part of this work.
