# KeeyX Native Migration — Phase 10

## Delivered in this working copy
- Added a native Android Java entry from the dashboard to the Club & League screen.
- Connected the screen to `NativeClubLeagueRepository` using the currently imported `.imlsave` document.
- Displays the saved career club, competition ID, season and current fixture.
- Displays club membership for the saved competition.
- Displays the next unplayed scheduled fixture and its match list when the save contains those fields.
- Displays a standings table calculated from recorded match results only, with played, goal difference and points.
- Highlights the user's current club in the standings.
- Provides a return-to-dashboard action.

## Data and behavior limits
- The screen is read-only. It does not invent match results, alter fixtures, or mutate club/league save data.
- Schedule detail fields are shown only when present in the save structure.
- Standings are computed from `played` records by the repository; they are not presented as live or predicted standings.
- The screen requires a valid imported save containing `my_league_state_v1` and `iml_world_v1` structures.

## Verification status
- Source-level inspection confirms the screen calls the existing native repository and is implemented with Android Java Views.
- No Gradle wrapper, installed Gradle executable, or configured Android SDK was available in the environment. Compilation and device execution are therefore NOT verified.
- This is an incremental migration stage, not the completed KeeyX application. Existing feature parity, audio migration, settings, and visual parity remain outstanding.
