# Phase 50 — Master League UI parity audit

## Scope
- Working baseline: Phase49 ML Focus No3D.
- Focus: Master League native Android UI.
- Coach gallery/photo assets and GLB player previews remain out of this work package.
- Preserve player/club/league/transfer/finance/contract/save repositories and `.Xsave` compatibility.

## Source-reference finding
`source-reference/index.html` is a 6,630-line 73ML save/editor interface. It defines a dark navy UI palette (`#0b1020`, `#121a2e`, `#18233b`, `#2a3a5c`), text colors (`#eef3ff`, `#93a4c6`) and blue accents (`#5aa2ff`, `#2f6fd6`), plus language, settings, glass/transparency, tabs, sheets, toast, and responsive layout behaviors.

Important: the inspected HTML is an editor/save-management reference, not a self-contained set of Master League match/club screens. Therefore parity work must reproduce its visual system and interaction conventions while using the native Master League data and screens. It must not copy HTML/WebView into the APK.

## Existing native Master League coverage
`KxMasterLeague.java` currently exposes:
- Beranda / home
- Jadwal
- Skuad
- Klasemen
- Transfer (Pasar, Scouting, Daftar jual, Pemain bebas, Riwayat)
- Perkembangan (rencana mingguan, latihan individu, catatan, akademi)
- Keuangan and Musim delegated to `KxMlPages.java`

`KxMlPages.java` currently exposes:
- Keuangan: Ikhtisar, Gaji, Riwayat
- Musim: Ringkasan, Statistik, Liga lain, Eropa, Riwayat

Existing native theme adaptation is centralized in `KxMasterLeague.applyTheme(KxUi)`. It maps active accent/background/text values into Master League palette values. Preserve this so popups, chips, cards, tabs, and menus remain consistent with the active theme.

## Parity gaps to verify and implement in subsequent UI passes
1. Match the reference's dark navy/card/line/text hierarchy while retaining active accent overrides.
2. Match compact rounded cards, chips, segmented tabs, sheets/dialogs, toast feedback, and responsive spacing.
3. Audit every Master League screen in portrait and landscape; ensure no clipped controls or inaccessible horizontal content.
4. Verify all visible controls have working actions and persist changes through existing repositories.
5. Verify theme changes refresh every Master League component, including dialogs and sub-tabs.
6. Verify Indonesian/English labels for all Master League navigation and actions.

## Explicit exclusions for this phase
- Coach portrait/gallery selection.
- GLB player model/3D preview assets and viewer.
- Any destructive change to player database, club database, league database, contracts, finance, transfers, or save schema.

## Validation status
- Input ZIP integrity: passed before this audit was added.
- No `.glb` entries in the Phase49 ML Focus No3D input package.
- No coach/manager-photo entries in the Phase49 ML Focus No3D input package.
- Android Gradle build and device UI tests: not run in this environment; do not treat source inspection as build verification.
