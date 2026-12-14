# KeeyX Native Migration — Phase 1

Status: **partial implementation; not a full-native release**.

## What was changed in this phase
1. Added `SaveFileCodec.java` in package `com.x.keeyx2`.
   - Reads gzip-compressed `.imlsave` files and plain JSON payloads.
   - Validates `format`, `schema`, table columns, and row widths.
   - Applies a 64 MiB decompressed-size ceiling.
   - Retains the original JSON text for an untouched import/export cycle, avoiding needless JSON re-serialization.
   - Supports marking the document dirty after native edits and exporting as gzip.
2. Updated `.github/workflows/build-apk.yml` so the codec is checked as a required source file and copied into the Android Java source directory during the existing build.

## Save fixture checked
The supplied Barcelona `.imlsave` fixture was independently decompressed and parsed:
- Format: `73ml-save`
- Schema: `6`
- Tables: `11`
- Rows: `43,586`
- Metadata sections: `41`
- Gzip → JSON parse → JSON serialization → parse comparison: structurally identical.

The fixture itself is not modified or bundled into this source ZIP.

## Important limitation
This phase does **not** complete the requested full-native migration. The current project still contains a 7.35 MB `index.html`, around 7.01 million characters of inline JavaScript, 41 script tags, and 298 DOM IDs. The current workflow still creates a Capacitor Android project and uses a WebView. Those parts must be replaced in later phases; they must not be described as native yet.

## Next migration work
1. Build native repositories/models around the save schema and test import/edit/export/reopen against the Barcelona fixture.
2. Port the editor's core business rules from JavaScript into Java, preserving table semantics and numeric precision.
3. Replace each HTML screen with Android Views/RecyclerViews and native navigation.
4. Move persistence, file picking/sharing, settings, PRO/VIP, and music controls behind native Java services.
5. Remove Capacitor/WebView only after all screens and workflows have native equivalents.
6. Run Android build plus device-level regression tests before calling the result full native.

## Files changed
- Added: `SaveFileCodec.java`
- Updated: `.github/workflows/build-apk.yml`
- Existing application source and original save fixture were otherwise left untouched.

## Phase 2 additions — Native player/save data layer
Added `NativeSaveRepository.java` and included it in the workflow's required-file validation and Android Java source copy step.

The repository exposes native operations for:
- Enumerating and finding players by card key or gameplayer ID/serial.
- Reading player summary fields and parameter arrays.
- Updating an individual parameter while synchronizing `_careerplan_base_parameters`, matching the existing editor's `setFit()` behavior.
- Updating overall, lock state, and uniform number in the stored player JSON.
- Reading/replacing the squad JSON while retaining the existing `squads` table layout.

The repository uses `SaveFileCodec.SaveDocument` and marks edits dirty before export. This is a native data-layer foundation, not yet connected to the current UI. The existing UI remains WebView/JavaScript and the current workflow remains Capacitor-based; full-native migration is still incomplete.


## Phase 3 additions — Native squad and career-plan repositories

Added:
- `NativeSquadRepository.java`
  - Reads the observed `squad_data.player_list` and `squad_gameplan.match_plan_settings.order` structure.
  - Maps match slots 0–10 (starters), 11–22 (substitutes), and 255 (reserve).
  - Assigns a player to a slot with occupant swapping, moves a player to reserve, and sets captain by player-list index.
  - Reads and updates offensive/defensive formation point coordinates while retaining other point properties and marking the correct offensive/defensive edit flag.
  - Reads the first coach reference without guessing its meaning.
- `NativeCareerPlanRepository.java`
  - Reads the observed five-cell careerplan row layout.
  - Finds rows by owner key/category, updates an exact tuple, inserts non-duplicate tuples, and removes rows by owner/category.
  - Keeps numeric owner/item keys opaque; their semantic meaning has not been established from the supplied source.

The workflow now validates and copies both new Java files.

## Phase 3 validation and limitations

The implementations were checked against the supplied Barcelona save's actual structures: one squad row, a 23-player squad list, a 40-entry match order, two formation plans, and 301 careerplan rows. This was a source/fixture structure check, not an Android compilation or gameplay regression test. The original fixture remains unchanged.

The Java repositories are data-layer components only. They are not yet connected to a native screen, and the existing app still uses HTML/JavaScript and a Capacitor WebView. Full-native status is not claimed.


## Phase 4 additions — Native player editor data layer

Added `NativePlayerEditorRepository.java`, wired into the GitHub workflow's required-file validation and Java source copy step.

The implementation ports editor operations whose parameter indexes and behavior are directly present in the existing `index.html`:
- Attribute edits synchronize `parameters` and `_careerplan_base_parameters`.
- Bulk attribute updates validate every index/value before changing the player.
- Boost uses the exact existing `Core.boostAbilities` range: indexes 14–40, excluding 33; existing baseline value 40 can optionally be skipped.
- Main position uses parameter 0; position proficiency uses 1–13 with values 0–2.
- Play style updates both `play_style` and parameters 61/62.
- Physical profile uses parameter 47 (100–230 cm), 48 (40–150 kg), and 43 (dominant foot 0/1).
- Skills are stored in `_skills`; duplicates are removed while preserving order.
- Overall, lock, and uniform number are updated with the same field names used by the existing data model.
- Player snapshots can be captured and restored as JSON copies.

## Phase 4 validation and limitations

The supplied Barcelona save was re-opened and inspected. Its `gameplayers` table contains 23 rows; each player JSON is stored in column 2, and the observed parameter arrays include indexes used by these editor operations. The current HTML editor confirms the boost range, position-fit mapping, play-style indexes, and physical-profile indexes described above. The fixture was read-only during this inspection and remains unchanged.

This phase adds a Java data repository, not a finished native editor screen. No Android compilation or device test has been performed. Existing app UI still runs through HTML/JavaScript in Capacitor; full-native migration is not claimed.


## Phase 5 additions — Native club, league, standings and transfer preview

Added:
- `NativeClubLeagueRepository.java`
  - Reads the current club, world club profiles, competition membership and current season metadata.
  - Lists clubs and world players in a competition.
  - Searches world players by name.
  - Produces the next unrecorded fixture.
  - Calculates a standings table from recorded match results only, with points, goal difference, goals scored and deterministic tie sorting.
- `NativeTransferRepository.java`
  - Validates a transfer proposal against the observed world-player and club records.
  - Checks active player status, source/target club existence, same-club transfers, fee/wage values and contract duration.
  - Reports whether the target club's world budget covers the fee.

Important safety boundary: transfer proposal is preview-only. It does not mutate club ownership, player ownership, finances, roster, contract tables or transfer history. The supplied project does not establish a complete, verified transaction contract for all those coupled game fields, so an unsafe partial transfer is not written into a user's save.

## Phase 5 validation and limitations

The supplied save structure was inspected: `my_league_state_v1` contains competition membership, recorded match results and the season schedule; `iml_world_v1` contains club/player records; `iml_finance_v1` contains finance and player relationships. The current Barcelona fixture has 20 clubs in its competition membership and 35 recorded fixture result sets. The source fixture was not modified.

These Java classes are data-layer components only. No native club/league screens are connected yet. No Android compilation, APK build or in-game transfer simulation has been run. Existing UI still runs through HTML/JavaScript in Capacitor, so full-native status is not claimed.

## Fase 6 — Finance & Contract Read Models (13 Dec 2026)

Added:
- `NativeFinanceRepository.java`: read-only finance overview, recent ledger entries, and ledger totals grouped by the exact saved `kind`.
- `NativeContractRepository.java`: reads squad contract records (`gameplayers` column 2 / `_iml_contract`), linked world-player wage/club details, and saved renewal-talk state.
- Renewal proposal preview estimates the weekly wage difference and 52-week delta using the stored wage unit.

Safety/compatibility boundary:
- No contract, wage, payroll, budget, renewal-talk, relationship, or transfer history is changed.
- No currency conversion is inferred. Values are returned in the units stored by the save.
- Renewal commit remains intentionally unimplemented because the game couples negotiation acceptance to several state updates (contract, payroll cap, renewal talk, and related state). A preview must not be mistaken for a completed renewal.
- These repositories are data-layer components only; native screens and end-to-end Android compilation/testing remain outstanding.


## Fase 7 — Native Transfer Market Read/Search & Offer Validation (13 Dec 2026)

Expanded `NativeTransferRepository.java` using the observed save fields:
- `iml_world_v1.players` and `.clubs`: list free agents, list a club's world players, search by player name/position, and return player summaries.
- `iml_world_v1.log`: read transfer-history entries where `kind` is exactly `transfer`.
- `iml_world_v1.w2`: expose the stored transfer-window end date/id and pending buy/sell queue counts.
- Offer preview now reports player position/overall/value/current wage/contract end, source and target clubs, projected target budget and payroll, and known budget/wage-cap checks.

Observed save fixture validation:
- World database contains 1,028 player records and 20 clubs.
- The fixture has free-agent records with `club=0` and `status=free`, a `w2` object with `to`, `win`, `buys`, and `sells`, and transfer history entries in `world.log` using `kind=transfer`.
- Existing world records include `value`, `wage`, `until`, `status`, `club`, and `card`; finance player relationships are keyed by world-player ID.

Important boundaries:
- This phase remains read/search/preview only. It does not transfer ownership or mutate player cards, finance relationships, club budgets/payroll, transfer queues, or history.
- The exact atomic transaction semantics are not fully established from the inspected fixture and code. Do not treat a preview as an accepted/committed transfer.
- No native transfer-market screen is wired yet. No Android compile/APK build or runtime test has been run.

## Fase 7 — Transfer Market & Fase 8 — Transaction Layer (13 Dec 2026)

Phase 7 transfer-market corrections:
- Free-agent listing now matches the observed save status `status="free"` and `club=0` (the previous phase's `status="active"` predicate was incorrect for the supplied fixture).

Phase 8 additions:
- `NativeTransferRepository.commitTransfer(...)` validates player ownership/status, target/source clubs, matching gameplayer card, contract record, budget, wage cap, and current transfer-window end date.
- On success it prepares cloned world/finance/player objects, then updates the observed save fields together: world player club/status/wage/contract expiry, club budget/payroll, gameplayer `_iml_contract.wage` and `_iml_years`, finance ledger `transfer-in`/`transfer-out`, and world transfer log.
- It marks `SaveDocument` dirty only after the in-memory replacements succeed; an exception during final replacement restores the original metadata strings and gameplayer row.
- It refuses a transaction when the player has no matching gameplayer card, when the transfer window has closed, or when club budget/payroll validation fails.
- It does not mutate `w2.buys` / `w2.sells`, finance global budget, or player relationships because their transaction semantics are not established by the inspected fixture.

Validation boundary:
- Save schema and transaction field shapes were inspected against the supplied Barcelona season-7 fixture, including historical transfer logs and finance ledger entries.
- ZIP integrity is checked below; Android compilation, runtime transaction tests, and full app integration have not been run. Do not treat this data-layer transaction as a finished native transfer UI.


## Direction correction — migrate the existing KeeyX APK, not a separate app

The agreed target is the existing KeeyX application migrated to a fully Native Android Java APK while preserving its current features, visual identity, and behavior. This is not a new app and not a Java component showcase.

See `NATIVE_MIGRATION_AUDIT.md` for the measured WebView/Capacitor dependencies and the required migration sequence. Do not call the current build 100% Native: its workflow still creates a Capacitor `BridgeActivity`, copies the 7.35 MB HTML page into `www`, and depends on WebView/JavaScript bridges. Existing Android View classes are partly overlays and still depend on web-originated state and callbacks.

The Phase 8 draft transfer-commit method is excluded from this migration baseline; it was not validated against the full application transaction behavior. Transfer remains at the prior Phase 7 preview implementation until the complete transaction contract and regression tests are established.

## Tahap Fondasi Android Native mandiri — 13 Desember 2026

- Ditambahkan proyek Gradle Android mandiri (`settings.gradle`, `build.gradle`, `gradle.properties`, `app/build.gradle`).
- Ditambahkan launcher `app/src/main/java/com/x/keeyx/MainActivity.java` berbasis Android `Activity` dan Android Views; tidak memakai WebView, Capacitor BridgeActivity, atau JavascriptInterface.
- Ditambahkan `AndroidManifest.xml`, tema native, dan ikon aplikasi.
- Dipindahkan codec serta 8 repository save ke source set Android aplikasi.
- Ditambahkan `.github/workflows/build-native.yml` untuk build APK debug dan mengunggah artefak bernama `KeeyX.apk`.
- Validasi lokal: manifest/theme XML valid; file Gradle dan workflow tersedia; source set aplikasi tidak mengandung WebView/BridgeActivity/JavascriptInterface.
- Belum dapat menjalankan Gradle build di lingkungan ini karena Gradle dan Android SDK tidak tersedia. Workflow GitHub harus menjadi build check pertama.
- Tahap ini hanya fondasi teknis. Launcher saat ini adalah layar status migrasi, bukan pengganti fitur KeeyX. Komponen lama yang masih terikat WebView sengaja tidak dimasukkan ke source set native agar tidak menyamarkan migrasi yang belum selesai.


## Tahap Native Save Manager — 13 Desember 2026

- Launcher `MainActivity` kini memiliki alur Android Storage Access Framework untuk membuka file save melalui `ACTION_OPEN_DOCUMENT`.
- File dibaca oleh `SaveFileCodec.read()`, termasuk validasi format `73ml-save`, struktur tabel, lebar baris, dan batas dekompresi.
- Repository `NativeSaveRepository` digunakan untuk memvalidasi dokumen sebelum mengganti save aktif serta menampilkan schema, jumlah pemain, dan total baris tabel.
- Ekspor memakai `ACTION_CREATE_DOCUMENT` dan `SaveFileCodec.write()` untuk menghasilkan file gzip `.imlsave`.
- Penanganan error impor/ekspor ditampilkan kepada pengguna melalui Toast; dokumen aktif tidak diganti jika proses impor gagal.
- Pemeriksaan lokal: XML manifest/tema valid; semua Java di source set memiliki package yang sesuai; tidak ditemukan WebView, BridgeActivity, atau JavascriptInterface di source set native.
- Build Gradle belum dijalankan karena executable Gradle tidak tersedia di lingkungan kerja ini. Workflow GitHub Actions tetap menjadi pemeriksaan kompilasi pertama.
- Batasan: fitur ini menangani impor/ekspor dan pembacaan ringkasan save. Belum ada layar native pemain/editor, skuad, klub/liga, transfer, keuangan, atau audio yang lengkap.

## Phase 9 — Native launcher navigation and player list (2026-12-13)

- `MainActivity.java` now imports the Android `View` type required by its root builder.
- Added a native Android action to open a player list from the currently imported `.imlsave` file.
- The list is populated through `NativeSaveRepository.getPlayers()` and displays player name, overall, and card identifier; it caps the visible list at 250 rows to keep the screen responsive.
- Added a return action to the native home/save-manager screen.
- This is a first native data screen, not yet a replacement for the full original player browser/editor. Player editing interactions and the original styling/animations are still pending.
- No Gradle/Android SDK executable is available in this working environment, so compilation and device behavior have not been verified here.
- Phase 9 follow-up: each native player row now opens an Android `AlertDialog` editor for Overall (0–150) and uniform number (0–99), backed by `NativePlayerEditorRepository`. Changes remain in the active in-memory save until the user exports it.


## Phase 11 — Native finance and transfer read screens (13 Dec 2026)

- Connected the native dashboard to a finance screen backed by `NativeFinanceRepository`. It displays saved budget fields and recent ledger entries without modifying the save.
- Connected the native dashboard to a transfer-market screen backed by `NativeTransferRepository`. It displays transfer-window metadata, free agents and recorded transfer history.
- Added the three repository classes to the Android source set: finance, transfer, and contract.
- Updated the native GitHub workflow to validate the required repository source files before attempting compilation.
- Source checks: Java delimiter counts are balanced; Android manifest and theme XML parse successfully; the Android Java source set contains no `WebView`, `BridgeActivity`, or `JavascriptInterface` references.

Limitations: finance and transfer screens are read-only. Transfer commits, contract editing, music/audio, settings, language, theme parity, full player editor parity, and full feature regression remain incomplete. Gradle/Android SDK are unavailable in this environment, so no APK compilation or device test is claimed.

## Phase 12 — Native contract overview screen (13 Dec 2026)

- Added a `Kontrak Pemain Native` entry to the Android home screen.
- Added a native Android screen backed by `NativeContractRepository.listSquadContracts()`.
- The screen lists each squad player's stored contract wage and end date, preferring the player contract object and falling back to the world-player wage/date fields when the contract object is absent.
- The screen is explicitly read-only. It does not create renewal offers or modify contracts, payroll, budget, or negotiation history.
- Static checks rerun after the change: Android manifest and theme XML parse; all 10 Java source files have balanced brace/parenthesis counts; the new action and screen method are present.

Limitations remain: this is a contract overview, not contract negotiation parity. The current app still lacks the complete original KeeyX UI, music/audio integration, settings/language/theme parity, and full feature regression. Android compilation and device testing remain blocked in this environment because Gradle and Android SDK are not installed. No APK is claimed.

## Tahap Integrasi Dashboard & Paket Update — 14 Desember 2026

- Kartu modul pada dashboard sekarang dapat ditekan dan diarahkan ke layar native awal yang memang sudah tersedia: daftar/editor dasar pemain, skuad/formasi, klub/liga, pasar transfer, kontrak, dan pengaturan.
- Status Musik & Audio tetap dinyatakan belum terintegrasi; kartu menampilkan pemberitahuan yang jujur dan tidak berpura-pura membuka pemutar yang belum ada.
- Ringkasan status dashboard diperbarui agar tidak lagi menampilkan seluruh modul yang sudah memiliki layar awal sebagai “Belum tersedia”.
- `applicationId` disetel ke `com.x.keeyx2.nativeapp`, `minSdk` tetap 26, dan versi default menjadi 1.0.1 untuk target update aplikasi yang sudah terpasang.
- Ditambahkan workflow `build-native-update.yml` untuk release signing menggunakan GitHub Secrets `KEYSTORE_BASE64` dan `KEYSTORE_PASSWORD` serta verifikasi APK.
- Workflow memberikan password ke proses Gradle melalui environment saat proses signing; nilai rahasia tidak ditulis ke source.

Batasan yang tetap berlaku: layar pemain masih editor dasar, transfer dan keuangan memiliki bagian read-only, kontrak berupa ringkasan, serta musik/audio belum dimigrasikan. Tidak ada klaim bahwa seluruh fitur APK lama sudah setara. Build Gradle/Android dan uji perangkat belum dijalankan di lingkungan ini.
