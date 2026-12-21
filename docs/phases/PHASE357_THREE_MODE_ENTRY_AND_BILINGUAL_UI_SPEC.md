# PHASE357 — Three-Mode Entry and Bilingual UI Specification

Status: approved design baseline; implementation pending.
Branch: `KeeyX-Update`
Scope: native Android Java UI only. No WebView, HTML, JavaScript, or Capacitor UI.

## Product direction

Brand the product as **Three Worlds. One Football Universe.** The first-run entry point presents three independent game worlds:

1. **X LEGACY** — Offline Master League / career. Local career data and the portable `.Xsave` format remain exclusive to this mode.
2. **X LEAGUE** — Online league. Server-authoritative clubs, official roster, divisions, fixtures, standings, and season progression. Online league data must not be written into `.Xsave`.
3. **X MAJESTY** — Global competitive ranking. A 30-day global season, competitive rating/points, server-persisted ranking history, and seasonal cosmetic/prestige rewards. No GM or wallet staking.

## Entry-screen requirements

- Build a dedicated native mode-selection screen before entering a world.
- Use three clearly differentiated editorial panels/cards with a short description and a single primary action.
- Keep a solid black / deep navy / graphite visual system, restrained accent, clean typography, and no global transparency or excessive glow.
- Use available club/player/stadium artwork only where the asset is verified; do not invent fake club identities or random player imagery.
- Show each mode's data boundary in concise copy:
  - X LEGACY: Local career · `.Xsave`
  - X LEAGUE: Online league · Server data
  - X MAJESTY: Global rank · 30-day season
- Reopening the app should restore the last selected world only if its navigation state is valid; otherwise show the selector. Returning to the selector must never reset any mode's data.
- Android Back from a world root returns to the mode selector, not directly into another world's data.
- The selector must adapt to portrait and landscape without clipping or hiding the primary actions.

## Mode boundaries

- Keep offline club budget / manager career money separate from Online Wallet IDR and from Majesty competitive points.
- Keep X LEAGUE and X MAJESTY as separate destinations and dashboards; do not combine them into one Online page.
- No world may mutate another world's saves, squad, club identity, ranking, wallet, or history when switching modes.
- Server-owned competitive results and ranks must be validated by the server.

## X MAJESTY season and rewards (approved)

- Season length: 30 days.
- Rank is based on competitive points/rating, not GM balance.
- End-of-season recognition tiers:
  - Top 1: Global Champion title and exclusive trophy.
  - Top 2–3: Elite title and special trophy.
  - Top 4–10: World Class title.
  - Top 11–50: Master title.
  - Top 51–100: Challenger title.
  - Top 101–500: Rising Star title.
- Seasonal rewards may include profile frames, badges, special kits, stadium presentation cosmetics, and trophies.
- Rewards are prestige/cosmetic items; do not make them redeemable for cash or a wagered balance.
- Preserve permanent season history and anti-cheat validation.

## Language support (approved)

Initial languages:
- Bahasa Indonesia (`id`) — default.
- English (`en`) — second language.

Requirements:
- Language selection is available in Settings and at the entry screen.
- All native UI strings, mode descriptions, tabs, buttons, dialogs, validation messages, notifications, and onboarding text use the selected language.
- Changing language must not alter, migrate, or reset game progress.
- Missing translations fall back to Bahasa Indonesia.
- Avoid hard-coded mixed-language UI; use centralized string resources / locale helper consistently.
- Verify pluralization, number formatting, and long labels in both portrait and landscape.

## Implementation sequence

1. Implement the mode selector and navigation state in native Java.
2. Split X LEAGUE and X MAJESTY into distinct screens and routes.
3. Redesign the X LEGACY dashboard with club identity, next fixture, latest result, and focused career shortcuts.
4. Introduce/complete centralized Indonesian and English strings across all entry and mode screens.
5. Verify mode isolation, Back behavior, first-run/reopen behavior, portrait/landscape layout, and accessibility.
6. Run unit tests and Android debug build; report CI evidence and device-testing status separately.

## Acceptance criteria

- A new user can choose one of the three worlds without needing an existing save.
- Selecting a world opens only that world's navigation and data.
- Switching worlds does not change or erase data in the other worlds.
- X LEAGUE and X MAJESTY are visibly and functionally separate.
- The language selector changes the complete entry/mode UI between Indonesian and English.
- The approved 30-day Majesty season and reward tiers are reflected consistently in UI copy.
- Existing `.Xsave` import/export behavior and all current features remain intact.
- No merge to `main`, release, or publication is part of this phase.
