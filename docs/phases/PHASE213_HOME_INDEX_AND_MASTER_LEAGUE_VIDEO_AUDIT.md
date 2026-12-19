# PHASE213 — HOMEPAGE INDEX PARITY AND MASTER LEAGUE VIDEO AUDIT

Date: 2026-12-19
Branch: main
Status: source audit completed; one navigation correction committed; pixel-level visual verification pending reference assets and device capture.

## Homepage audit

Inspected:
- `MainActivity.java`: startup opens `home` after splash.
- `GameShell.java`: shared native header, home tabs, responsive dock, fullscreen/immersive handling.
- `GameScreens.java`: `home/Ikhtisar` dashboard.

Existing index-parity elements found:
- KeeyX wordmark and club crest header.
- Portrait bottom navigation with five tabs: Ringkasan, Pemain, Keuangan, Pelatih, Sejarah.
- Transparent bottom tab surface.
- Club summary card with league, season, round, rank, points, W/D/L, date and player count.
- Quick actions and notes card.
- Responsive landscape navigation rail.

Mismatch found and corrected:
- The homepage header club crest previously opened the separate legacy `club` section.
- It now opens `Master League > Klub`, preserving the user's requested rule that the club management page lives inside Master League rather than as a separate homepage destination.

## Master League audit

Inspected:
- `GameShell.java`: landscape immersive mode, ML rail, ML identity row, quick actions and grouped navigation.
- `KxMasterLeague.java`: ML page routing, theme mapping, page layout, dashboard and match hero.
- `KxMlPages.java`: finance, players, contracts and season-related pages.

Existing structures:
- ML is locked to landscape and hides system bars while active.
- ML has a club crest rail, six navigation groups, identity row and quick actions.
- Club pages are accessible through the crest and include Klub, Skuad, Pemain, Kontrak, Penghargaan and Taktik.
- ML home dashboard contains next-match hero, club stats, fixture strip, recent results and fans panel.
- Season pages include standings, fixtures, statistics, other leagues and Europe.

## Required visual verification still open

The exact reference videos/screenshots named in earlier project discussions are not present in the current repository tree or current file retrieval results. Therefore this source audit cannot honestly certify pixel parity, exact spacing, animation timing, overlay position, or every ML screen against the video.

Before claiming parity, compare device screenshots for:
1. Homepage header, logo/crest position, summary card, quick actions, bottom navigation and transparent surfaces.
2. ML landscape full-screen bounds, left rail, crest placement, identity/header row, tabs and action buttons.
3. ML Beranda, Klub/Skuad, Pemain, Kontrak, Penghargaan, Transfer, Keuangan, Musim, Jadwal, Statistik and Europe.
4. Popup, dropdown and overlay theme/accent behavior.
5. Content clipping and safe areas on the target Android 12 phone.

## Validation

- Homepage crest navigation correction committed to `main`.
- No APK build or physical-device screenshot comparison is claimed in this phase.
- CI result must be checked independently; this change must not be described as visually verified.

## Next gate

Use the original index.html and reference videos to produce a screen-by-screen comparison matrix, then adjust only demonstrated mismatches while preserving all existing features and .Xsave behavior.
