# KeeyX PES2018 UI Reference Audit

Branch: `KeeyX-UI-Reference-Audit`  
Base: `KeeyX-Duel`  
Scope: native Android UI and floating volume/music controls. The `main` branch is not modified.

## Reference coverage

| Reference area | Current native screen / behavior | Audit result |
| --- | --- | --- |
| Beranda | Native home / Match Center with club, season, next match, results, status and quick actions | Existing |
| X Legacy | Career entry, new career, save slots, plus six direct-access cards for Career, Squad, Transfer, Tactics, Training and Facilities/Assets | Extended |
| X League | Server-backed registration, competition dashboard, schedule, standings and online club actions | Existing |
| X Majesty | All Rank profile, official squad selection, matchmaking and ranking points | Existing |
| Pemain | Save-backed player table, search/filter, player details and offline editor | Existing |
| Database / Pemain | Reuses the active-save player database | Added as a Database tab |
| Database / Tim | Lists clubs from active-save competition membership; search and club detail | Added |
| Database / Liga | Lists leagues with real member lists and round state; opens standings/schedule | Added |
| Database / Kompetisi | Uses saved European competition phases, tables and matchdays; links to online worlds | Added |
| Database / Lainnya | Data Pack, commentator pack and PESDB pack manager | Reused |
| Mod & Aset | ZIP/CPK patch installer with user-selected categories: face, kit, stadium, ball, scoreboard, UI theme and other | Extended; category labels are user-assigned, not guessed from archive contents |
| Aset 3D | Body Global Model v11 source-pack download and integrity verification | Existing; verification does not mean the model is assembled or installed in-game |
| Taktik | Native formation, instructions, playing style and set-piece controls | Existing |
| Pengaturan | Umum, Tampilan, Kontrol, Audio, Penyimpanan, Online, Update, Tentang, plus the existing VIP/theme/asset/music/account/wallet routes | Extended |
| Floating Control | Volume, vinyl playback and music panel icons visible together by default; optional single-vinyl mode | Adjusted |
| Dock customization | S/M/L presets, fine size slider, transparency, edge visibility, icon gap and remembered position | Existing + S/M/L presets |

## Video reference used

The uploaded PES 2018 Master League gameplay video is approximately 47 minutes long. The reviewed flow includes manager/team setup, transfer-window actions, squad selection, tactical setup, match kickoff, live match play and the final result/report. These are used as workflow references for the native career, transfer, squad, tactics and match-report screens; this app is not claimed to reproduce the original console PES match engine one-to-one.

## Data integrity and known boundaries

- Database tabs read the active `.Xsave`. When no save is active, the UI asks the user to open/import one rather than showing fabricated players, teams or standings.
- The mod category selected at import is saved as a label. KeeyX does not claim to infer whether an archive contains face, kit, stadium, ball or scoreboard assets.
- The Body Global Model screen verifies the downloaded source archive only. Assembly, installation and in-game deformation validation remain separate work.
- Facilities/Assets quick access currently opens the existing mod/asset workshop; it is not a fully simulated stadium-facility management system.
- The uploaded console gameplay is a reference for flow and visual organization, not an implementation source for console-only assets or proprietary game code.

## Validation

The branch enables the existing native regression workflow. It runs JVM unit tests, PES parser/tool tests, and a native debug APK compile. Release signing remains governed by the repository's CI signing configuration and is not changed here.


## Floating Dock Music launch regression — 26 December 2026

A source-level review found that the Dock's Music button called
`PackageManager.getLaunchIntentForPackage()`, then passed an extra to `MainActivity`.
That necessarily foregrounded the KeeyX app before the player was shown, contrary to the
direct-open requirement.

The Music action now targets the existing `KxMusicPanelActivity` directly. This Activity is
declared in `AndroidManifest.xml` as a non-exported, single-instance Activity and creates the
standalone `KxMusicOverlay` player. Vinyl tap/play-pause behavior remains separate. A JVM
regression test locks the Music route to `com.keey.x.KxMusicPanelActivity`, not
`com.keey.x.MainActivity`.

Validation still pending after this source change: branch CI and signed Release artifact
verification. Device interaction must still be tested on the target Android phone; code/CI
cannot prove the on-device launch transition.


## Database custom-league enumeration — 26 December 2026

The Database / Liga and Database / Tim views now retain the fixed built-in league catalogue
and append additional positive numeric competition IDs found as object entries in
`iml_news_leagues_v1.leagues` from the active save. Invalid keys, non-object entries,
non-canonical numeric forms and duplicate IDs are ignored; custom IDs are sorted so their
display order does not depend on JSON object iteration order. The regression suite verifies
catalogue preservation, custom IDs, deduplication and invalid-entry filtering.

This does not claim that every PES competition is present in every save: the UI can only
show state that the imported save actually contains.


## Mod installer replacement safety — 26 December 2026

A further storage audit found that reinstalling a mod deleted the previously installed patch
folder before the new archive had finished copying. A failed copy could therefore leave a
partial mod and lose the last working install.

The installer now copies selected files into a temporary sibling folder first, validates file
entry names against duplicate/traversal-like basenames, and promotes the completed folder by
renaming the old install to a backup and the staging folder to the target. If promotion fails,
it attempts to restore the previous folder; if restoration is rejected, the error identifies
the preserved backup folder. Staging cleanup is best-effort and never intentionally removes
the previous install. JVM regression tests exercise successful replacement, promotion failure,
backup failure and failed rollback. SAF provider/device integration remains to be verified.
