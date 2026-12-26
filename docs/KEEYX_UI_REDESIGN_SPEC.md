# KEEYX — UI / UX REDESIGN SPECIFICATION

**Product:** KeeyX · **Repository:** `keeyx666/Native-Project` · **Branch:** `keeyx-gptx`  
**Baseline:** `cbf92da70a7865fd16310aca509f9d89cf07774c` · **Package/version:** `com.keey.x` / `1.0.0`  
**Runtime:** Android-native Java views only. No WebView, embedded HTML/JavaScript UI, or Capacitor.

## 1. Product identity

The visible product name is **KeeyX** only. Do not append “Native” or display “Native KeeyX Football”, “KeeyX Native Football”, or “KeeyX Football Platform”. Native Android is an implementation detail, not product naming.

- Slogan: **Your Football Career, Your Control.**
- Tagline: **Three Worlds. One Football Universe.**
- Worlds: **X LEGACY**, **X LEAGUE**, **X MAJESTY**.
- X LEGACY: offline Master League. X LEAGUE: server-managed online league. X MAJESTY: points-based All Rank.
- All matches are automatically simulated. Users manage clubs, players, formation, tactics and substitutions. No manual player control and no betting.

## 2. Visual tokens

| Token | Target | Use |
|---|---|---|
| Canvas | `#030711`–`#050914` | Main background |
| Deep navy | `#08152A` | Navigation / secondary canvas |
| Panel | `#0B1C35` | Cards |
| Raised panel | `#102849` | Selected surfaces |
| Line | `#1B416D` | Outlines |
| Text | `#F2F7FF` | Primary copy |
| Muted | `#91A9CB` | Metadata |
| Electric blue | `#149BFF` | Main interaction |
| Cyan | `#2CCBFF` | Focus and live state |
| Gold | `#D6B45C` | VIP / achievement only |

Default UI has no purple accents. Club colors belong on crests, kit previews and small identity details, not full-app surfaces. VIP theme choices may change approved theme tokens while retaining black/navy contrast and blue/cyan KeeyX identity. Do not theme gameplay assets.

Prefer opaque, high-contrast surfaces. Glass effects remain limited to compact overlays and must not reduce readability.

## 3. Native component architecture

Extend existing foundations rather than replacing them:
- `KxDesignSystem`: typography, spacing, cards, surfaces, buttons, chips, page gutters and columns.
- `KxUi`: Android view helpers and palette handoff.
- `KxTheme` / `ThemeManager`: VIP theme preferences and club identity, subject to palette limits.
- `GameShell`: persistent root, portrait dock, landscape rail, orientation and viewport handling.
- `GameScreens`: native page content and existing feature actions.
- `KxDialog`, `KxToast`, `KxPanels`: common dialogs, notices and settings panels.

Presentation code must not bypass repositories, save integrity, entitlement checks or server-authoritative rules. Preserve routes and action handlers.

## 4. Global chrome

**Portrait:** compact KeeyX/club header, measured content width, consistent gutters, bottom dock above gesture-navigation insets. Long navigation may scroll horizontally.

**Landscape:** immersive layout with persistent left rail; content fills all remaining usable width. Club, season, wallet, VIP and utility actions share a compact header. Split columns only when measured width supports them.

**Both:** subtract system bars, cutouts, IME and navigation rail before calculating content width. Avoid fixed-width overflow, nested scroll traps, clipped text and stacked overlays. Important actions target at least 48dp. Preserve explicit orientation switching.

## 5. Splash and first run

Use the KeeyX wordmark only, stadium-night lighting and restrained cyan/blue illumination. Show the approved tagline and slogan exactly. Progress reflects actual initialization stages. Do not introduce unlicensed player imagery or copied game UI.

## 6. Home dashboard

Use this hierarchy from the supplied reference:
1. KeeyX identity and active-club header.
2. **Three-player squad spotlight.** Source actual active-roster IDs and existing photo/PESDB mapping. Tapping one player changes the spotlight order. Missing portraits retain the safe silhouette fallback; never invent player imagery.
3. Three independent world cards: X LEGACY (offline career, electric blue), X LEAGUE (official online, cyan), X MAJESTY (global rank, gold). Keep the three routes independent and avoid purple.
4. Career snapshot: crest, season, points, table position, W/D/L, goal difference and next fixture.
5. Match centre: upcoming simulated match, recent results and archive.
6. Quick management: squad, tactics, transfer, training, contracts and finance.

The photo view is the safe first-stage hero. Do not put Filament on the critical dashboard path until native library linkage, rig, skinning and Android devices pass runtime validation. The known Android 12 native-library crash remains a hard warning.

## 7. World-specific screens

### X LEGACY
- Offline Master League, career creation, .Xsave open/export and season archives.
- 30-player squad; 11 starters, 13 bench players and remaining roster slots retained.
- Pitch/bench retain portraits, stable IDs, drag/drop substitutions, captain selection and formation-position editing without gesture conflicts.
- One photo-size slider applies to pitch and bench: 32–80dp.
- Club crest watermark is theme-aware but never obscures tactics/player data.
- Preserve transfer, contract, academy, training, development, retirement/regeneration and season statistics.

### X LEAGUE
- Official state and roster are server-authoritative.
- 14-day season; automated schedule at 09:00, 16:00 and 19:00 WIB.
- Entry fee: 25 million GM per club per season.
- 30-player squad, 11 starters, 13 substitutes; roster locked for the season.
- No online attribute editor or dependency on offline career data.
- UCL positions 1–4; UEL positions 5–8.

### X MAJESTY
- All Rank, points-based.
- No betting, stakes or per-match GM deductions.
- Simulated match results, score and rank validated by the server. Client-side changes are never authoritative.

## 8. Player, editor and database screens

- Roster rows show proper-case names, position, age, OVR, condition and club.
- Player detail groups portrait/preview, identity, attributes, profile, history and season statistics into consistent tabs.
- Player Editor is offline-only and VIP-gated in UI and policy; online attributes remain immutable.
- Identity uses internal card ID plus mapped provider/PESDB ID; never interchange them.
- 3D preview keeps a portrait fallback until native engine linkage and deformation pass device tests.
- Data Pack screens expose source, mapping, validation and sync state. A catalog/preview is not proof of distribution rights.

## 9. Music and floating control

There is one visible floating control, not a separate music orb and volume orb.

- Tap opens compact volume up/down, mute and **Open music panel** actions.
- Artwork accent comes from the current artwork. White/neutral artwork uses a neutral light accent. Blue is fallback only when artwork is absent or unreadable.
- Artwork remains still; only mechanical reel/deck parts animate.
- Preserve size, position, visible fraction, edge docking and safe-inset preferences.
- Portrait panel is vertical and compact. Landscape puts deck/player left and playlist right.
- Add/Clear playlist actions exist only in the in-app library. Outside-app overlay exposes only **Open** and **Power**; it is not a second music manager.
- Preserve audio focus, Bluetooth/TWS, timer, fade-in/out, playlist backup, 250-song VIP limit and verified VIP checks.
- Free gets ten approved built-in tracks with foreground-only playback; no VIP overlay, background music or premium editor.
- Equalizer/output policies need regression tests; do not add gain that clips audio.

Current source contains `VolumeService`, `KxMusicOverlay`, `KxMusicBubble` and `KxMusicPanelActivity`. Single-visible-control coordination partly exists, but outside-app action surfaces and legacy fallback paths need a focused audit. Do not delete services before lifecycle, permission-revocation, Android 12 and background-playback regression tests.

## 10. Login, profile, chat, leaderboard, VIP and settings

- Login: account/session, email OTP, resend state, expiry, loading, error and recovery. Show success only after verified server session.
- Profile: account status, display name, language, club identity and verified entitlement.
- Chat: Global/Indonesia rooms, readable messages, report/block, appeal state and moderation history. Never reveal reporter identity to another player.
- Leaderboard: rank, points, played and win/loss from verified season state.
- VIP: feature comparison and server-verified entitlement. Payments remain sandbox-only until provider approval/release gates pass.
- Settings: System Default / Indonesian / English, appearance, notifications, audio, floating controls, save, privacy/security and account.
- Show effective setting state, not only stored preferences. Dialogs, bottom sheets, dropdowns, popups and toasts share tokens and remain accessible with TalkBack, keyboard and rotation.

## 11. Free / VIP boundary

| Capability | Free | VIP |
|---|---|---|
| Core career, league and rank | Available | Available |
| Standard navy/blue theme | Yes | Yes |
| Theme/accent selection | No | Yes |
| Ten approved built-in tracks | Foreground only | Yes |
| Imported playlist / up to 250 tracks | No | Yes |
| Equalizer, timer and extended music controls | No | Yes |
| Background playback / floating overlay | No | Yes |
| Offline Player Editor | No | Yes |
| Competitive online advantage | Never | Never |

Server-verified entitlement is the access boundary. Hiding a control is not authorization.

## 12. Motion, performance and accessibility

Use native 160–240ms state transitions; drive continuous mechanical movement from VSYNC / `postOnAnimation`; pause detached, hidden or backgrounded animation. Respect `KxPerf.lite`. Test cutouts, gesture navigation, IME, large fonts, TalkBack, keyboard focus and both orientations. Do not claim FPS, thermals or battery improvements without measurements.

## 13. Baseline audit

| Area | Existing source | Status |
|---|---|---|
| Shared design system | `KxDesignSystem`, `KxUi`, `KxTheme` | Foundation exists; visual QA open |
| Portrait / landscape shell | `GameShell`, viewport policies | Source exists; device QA open |
| Splash / brand | `KxSplash`, `NativeModeSelector`, `KxLoginGate` | Copy aligned in this batch; visual QA open |
| Three-player spotlight | `PlayerPhotoView`, `NativeCareerRepository` | Initial interactive portrait spotlight added; not 3D |
| Three worlds | `NativeModeSelector`, `GameScreens`, `GameShell` | Routes/screens exist; complete redesign partial |
| Music / combined control | `VolumeService`, `KxMusicOverlay`, `KxMusicBubble` | One visible control partly coordinated; external action contract open |
| VIP / Free | Native VIP gates and backend entitlement | Source guards exist; expiry/revocation/device regression open |
| Language | `KeeyXLocale`, Android resources | System/ID/EN paths exist; full translation audit open |
| PES / 3D | Filament, glTF, photo mapping, asset tooling | NOT READY for dashboard-wide 3D; runtime and rights gates open |
| Release | CI / `RELEASE_EVIDENCE.md` | NOT READY; device QA, asset rights, signed release and approval remain |

## 14. Acceptance checklist

- [ ] KeeyX wordmark only; exact slogan and tagline.
- [ ] Every screen family uses shared tokens and retains existing actions.
- [ ] Portrait/landscape have no clipping, overflow or hidden primary controls.
- [ ] Three worlds remain separate and obey their rules.
- [ ] Three-player hero uses actual active-roster identities and safe photo fallback.
- [ ] One floating control; no duplicate orb or obsolete mini bar.
- [ ] In-app and outside-app music obey separate action contracts.
- [ ] Free/VIP grant, expiry, revocation, offline and reconnect paths pass.
- [ ] Online roster, results, rank and entitlement remain server-authoritative.
- [ ] Android device, accessibility and native CI checks pass.
- [ ] Signed release remains blocked until every other release gate passes.

**Status:** This specification and initial brand/hero/test-contract work do not mean the entire redesign, 3D renderer, device QA or release is complete.


## Follow-up — Unified volume HUD and shared UI polish

At code/test SHA `38d2754b4f4de266a48a97a0332d536b3299358e`, the single combined floating control contract is: tap opens a 0–15 volume HUD, 520ms hold opens the existing KeeyX music panel, and drag repositions/docks the orb. The expanded controls expose +/- , mute, the device media-stream slider, **BUKA PANEL MUSIK**, and close. The existing music service/player panel are reused; no second playback engine or floating orb is added.

Common native page/control tokens were refined for consistent spacing and touch targets. The native selector accents are X LEGACY electric blue, X LEAGUE cyan, and X MAJESTY gold. Default UI avoids purple.

Native CI [51982551225](https://github.com/keeyx666/Native-Project/actions/runs/51982551225) passed on this code/test SHA, including all JVM tests, PESDB tooling, debug APK compilation/identity, .Xsave checks and All Rank contracts. CI is not a substitute for Android 12 physical-device, audio-routing, accessibility, screenshot or 3D runtime verification. Release remains NOT READY.


## Follow-up — Responsive viewport and narrow-landscape fixes

At code/test SHA `0c29d0f8d6ef0f9f33d6068ffd1c46eae026efb0`, viewport-driven layout fixes now cover the compact phone and landscape cases found in the source audit:

- Dashboard action cards, summary stats and player stats derive their column count from measured content width and density. Compact portrait widths keep a single column; two columns appear only when the minimum card width fits.
- Shared native data tables hide optional `landOnly` columns until the content viewport meets the shared landscape-width breakpoint.
- Career editor form fields use the shared usable-width landscape breakpoint rather than switching to columns merely because width exceeds height.
- X LEGACY standings use a dedicated 900dp threshold for the standings table plus its fixed 250dp matchday panel. Below it, the table retains horizontal scrolling and the matchday panel sits below.
- X LEGACY dashboard main/side split uses a 760dp threshold; narrower phone landscape stays vertically stacked, and stat tiles remain two columns.

Native CI [51985107148](https://github.com/keeyx666/Native-Project/actions/runs/51985107148) passed on this code/test SHA, including source hygiene, fixture checks, JVM tests, PESDB tooling, debug APK compilation/identity, .Xsave validation, backend syntax and All Rank contract tests.

Physical-device screenshots, real Android 12 visual/interaction/accessibility checks, 3D renderer validation and release gates remain open. This batch does not approve signing, deployment or release. Release remains **NOT READY**.


## Follow-up — Narrow-landscape Master League panels

At code/test SHA `7cd04268cd81b1b8d43ec58246bbd583b25f72cc`, X LEGACY's remaining landscape splits now use screen-specific usable-width thresholds instead of the generic landscape breakpoint:

- Calendar + selected-match panel: 640dp.
- Round list + match-result scoreboard: 600dp.
- Pitch + substitutes table: 680dp.

Below each threshold the screen uses its stacked composition, keeping fixed-width panels and team/player names from competing for phone-width content. Dedicated policy unit tests and source-layout regression checks were added.

Native CI [51985690517](https://github.com/keeyx666/Native-Project/actions/runs/51985690517) passed on this code/test SHA, including JVM tests, PESDB tooling, debug APK compilation/identity, cloud .Xsave validation, backend syntax and All Rank contracts.

Physical-device screenshot, touch, accessibility and performance QA remain open. No Filament 3D runtime proof, signed release or deployment is claimed. Release remains **NOT READY**.
