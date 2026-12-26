# Verification refresh — 26 December 2026 (Gptx integration branch)

- Current integration branch: `keeyx-gptx`; application version remains **1.0.0**.
- Latest native verification: [Native unit tests run 51950527004](https://github.com/keeyx666/Native-Project/actions/runs/51950527004) — **SUCCESS**. The run completed repository hygiene checks, JVM tests, PESDB Release Data Pack tooling tests, Debug APK compilation, cloud `.Xsave` validation, backend syntax and All Rank contracts.
- This proves the tested source compiles to a **Debug APK** and the listed automated tests pass. It is not a signed Release APK build, a physical-device test, or evidence of complete feature parity.
- The Gptx integration imported newer OTP/backend, Midtrans signature verification, Admin email OTP/MFA, All Rank capacity, cloud-save revision synchronization, and migrations 049–055 from Staging. These backend changes are covered separately by Backend tests run 51950526931 and isolated capacity run 51950368888.
- The separate capacity run passed at 1,000 synthetic VUs with `PG_POOL_MAX=20`; it uses disposable PostgreSQL 16 and a localhost SMTP sink, not a real mail provider or production Railway environment.
- **Still open:** physical Android portrait/landscape and full interaction regression; end-to-end OTP on a real inbox and Admin MFA enrollment; Midtrans Sandbox transaction scenarios; complete gameplay/physics/AI audit; full PES18 asset mapping and runtime integration; anti-cheat/moderation abuse tests; backup/restore drill; and signed Release APK/device verification.
- Do not label KeeyX a complete full-native replacement or READY FOR RELEASE until the directive's critical gates and device checks are independently proven. The historical entries below are retained as dated records and should not override this refresh.

---

# KeeyX Native Migration Status — 14 December 2026

## Current build target
- Android package ID: `com.keey.x`
- App label: `KeeyX`
- Minimum Android: API 26 (Android 8)
- Build: GitHub Actions workflow `Build KeeyX Native APK` (`.github/workflows/build-native.yml`)

## Implemented native foundation
- Android Java `Activity` launcher and native Android Views.
- `.Xsave` import/export (with legacy `.imlsave` import compatibility) through Android Storage Access Framework and `SaveFileCodec`.
- Native save repositories for player data, squad, club/league, finance, transfer and contract data.
- Basic native player list/editor and native finance/transfer read screens.
- Native theme data/manager.
- Native music service using Android `MediaPlayer`, persistent URI permissions, playlist queue, previous/next, notification controls, background playback, audio focus and saved volume. Volume changes are now applied to the active player as well as persisted.

## Not yet complete / not certified
- Full parity with the original KeeyX application is not achieved.
- A native floating music popup is present with playback controls, mode selector, volume control, track title/status, and album-art fallback; artwork extraction is integrated for readable local audio URIs. Shuffle/playlist mode logic and notification/media-session controls have source-level implementations. Sleep timer, online Audius integration, and full legacy music settings are not yet ported or device-certified.
- Full player editor, transfer commits, contract editing, complete club/league/schedule/table screens, full theme/language parity and all original interactions remain incomplete.
- The legacy HTML/JavaScript is retained under `baseline/legacy-hybrid` for reference only; it is not included in the Android source set.
- No local Android build or device runtime test is claimed. The environment used for this handoff has no configured Android SDK/Gradle installation. GitHub Actions must perform the first compile check.

## Release gate
Do not label this package a complete full-native replacement until GitHub Actions build succeeds and the APK passes device regression tests for import/export, player editing, squad, clubs, finance, transfers, music, background playback, volume, navigation and theme behavior.

## 14 Dec 2026 — International language foundation
- Added `KeeyXLocale` using BCP-47 language tags, persistent app-language preference, device-default mode, and Android/ICU locale inventory.
- Added a language selector in Native Settings. It lists language/region variants available from the Android runtime and applies locale + RTL layout direction on Activity recreation.
- Important scope note: this is locale-selection infrastructure, not a claim that every hard-coded UI string has been translated. Full country/language coverage requires professionally reviewed translation resources for every target locale and a complete pass over all UI strings. Missing translations currently fall back to the existing app text; they are not silently machine-translated.

## 14 Dec 2026 — International locale selector update
- The language selector is now searchable by language name, native-language name, region, or BCP-47 tag.
- Locale entries display both English and native names, plus the exact language-region tag.
- The selector enumerates the locale inventory supplied by the Android runtime on the device. This is device/runtime locale coverage, not a guarantee that every country has a dedicated locale or that every displayed locale has a completed KeeyX translation.
- Selecting a locale persists the BCP-47 tag and recreates the Activity so Android formatting and RTL direction can be applied.
- Translation completeness remains a separate release task: native hard-coded strings must be moved to resources and reviewed translation bundles must be supplied for each supported language. Missing translations must remain explicit fallbacks rather than fabricated translations.

## Internationalization Phase 3 (14 Dec 2026)
- Settings and language-picker UI now use Android string resources.
- Resource translations added for Indonesian, English (default), Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese.
- Indonesian locale variants are prioritized at the top of the locale list.
- This is a partial UI translation, not yet full-app/global-language completion. Other screens still contain hard-coded strings and fall back to default resources.
- XML parsing and resource-key coverage checks passed. No Gradle wrapper is present, so APK compilation/device verification was not performed.

## 14 Dec 2026 — Internationalization Phase 4

Added a fixed-label localization layer to MainActivity for core Dashboard/Save Manager entry points, player list, squad/formation headings and action buttons. Labels are available in Indonesian, English, Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese. Dynamic save/player data is not translated. This is partial screen-label coverage only; toasts, many dialogs, and remaining module strings still need resource extraction and translation. No APK build or device regression test is claimed by this update.


## 14 Dec 2026 — International locale phase 5

- Added translated fixed interaction copy in the native main activity for the nine bundled language choices: Indonesian, English, Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese.
- Covered common save import/export feedback, audio selection/loading feedback, player and squad actions, formation dialogs, and module read/save errors.
- Applied the same translation lookup to relevant toast messages and dialog titles/actions while preserving dynamic error details and user/save data.
- This remains partial UI coverage. It does not certify every screen, service notification, accessibility label, or every runtime locale.
- Build and device regression tests are still required; no APK build is claimed for this phase.

## 14 Dec 2026 — `.Xsave` round-trip audit (Phase 14)
- Confirmed the supplied `.Xsave` fixture is GZIP containing `keeyx-career-save` with nested `career.sourceSave` (`73ml-save`).
- Reviewed the native codec path: repositories edit the nested source save; dirty export writes it back into the outer career envelope while retaining other career metadata.
- Added `tools/scripts/test_xsave.py` and `docs/i18n/INTERNATIONALIZATION_PHASE14.md` for repeatable offline fixture validation.
- Structural fixture test passed (11 tables, 43,586 rows); this is not an Android device test or APK build.


## 14 Dec 2026 — Package identity and release workflow checkpoint
- Canonical Android `applicationId` and Gradle `namespace` are `com.keey.x`; active Java source and JVM test packages use the same package.
- Moved the remaining two JVM test files into the matching `app/src/test/java/com/keey/x/` source-set directory.
- Both GitHub Actions workflows now provision Android SDK explicitly before Gradle test/build steps.
- Backend automated tests: 100/100 passed in the local Node test runner.
- Native audio policy smoke checks: 17/17 passed. Static project audit: 10/10 passed.
- These checks do not substitute for Android Gradle compilation, APK signing, or physical-device regression. No APK build or device test is claimed in this environment.
- Changing package ID from `com.x.keeyx2` to `com.keey.x` creates a distinct Android install identity; same signing key is required for subsequent updates of `com.keey.x`, and old app data is not automatically migrated.

## 14 Dec 2026 — Phase 185 package identity and release preflight
- Removed the unused duplicate `app/app-build.gradle`; `app/build.gradle` is the single canonical Android module build configuration.
- Added release-contract tests requiring every Java file in the Android source set to declare `package com.keey.x;` and ensuring the stale alternate build script stays absent.
- Backend test suite: 102/102 passed.
- Focused native release-contract tests: 9/9 passed.
- Audio policy smoke checks: 17/17 passed.
- Static project audit: 10/10 passed; Android manifest XML parsed successfully.
- ZIP CRC/integrity is checked in the handoff packaging step.
- Android Gradle compilation/JVM tests and device tests remain unverified because this runtime has no Gradle executable, wrapper, or configured Android SDK. Signed release requires the owner's persistent keystore and CI secrets.


## 14 Dec 2026 — Phase 189 encrypted `.Xsave` preflight
- The read-only Python save inspector now recognizes the `KXSV2` AES-256-GCM envelope used by the Android codec.
- Password input is environment-only (`KEEYX_XSAVE_PASSWORD`); no password is placed in command arguments, source files, or logs.
- Bounded GZIP decompression and fail-closed handling cover missing/wrong passwords and modified ciphertext.
- Deterministic encrypted fixture checks passed 4/4. Backend tests passed 106/106; static audit passed 10/10; focused Android release-contract tests passed 13/13.
- The supplied December 6 `.Xsave` was recognized as encrypted but not decrypted in this run because no password was supplied. The file remained read-only.
- Android Gradle compilation and physical-device import/export remain unverified.


## 15 Dec 2026 — Phase 205 full native career editor
- Native screens added for Home dashboard + quick actions, searchable/sortable player list, full player editor
  (identity, profile, age, nation, CA/PA, contract, main position + 13 position proficiencies, play styles,
  skills, all 26 ability attributes, health), XI pitch with swap/captain, club funds, coach, season history & trophies,
  and history cleanup with automatic private backup/restore.
- Player names are resolved from the save's world data, so every native screen shows real names.
- Music sleep timer added to the native service.
- See docs/phases/PHASE205_FULL_NATIVE_CAREER.md. APK build and device regression are still required.


## Phase 206 (15 Des 2026) — UI Matchday, VIP offline, Data Pack, mode ringan, R8
- UI dirombak jadi desain orisinal "Matchday" (KxUi/GameShell/GameScreens/PitchView): dock melayang,
  papan skor LED, papan taktik pelatih, dua orientasi lewat tombol. Tidak meniru UI game.
- Nama klub asli (180), nama skill buatan KeeyX (57), avatar pemain orisinal (tanpa gambar game).
- VIP offline via Kode VIP (NativeProCode/VipStatus) kompatibel kode lama; gerbang fitur VIP di editor
  massal & dana. Workflow Buat Kode VIP.
- SaveIntegrity menandai semua jalur edit (fail-closed kompetitif/online).
- Data Pack (zip/rar + password, resume, resolver MediaFire & GoFile). Mode ringan HP kentang (KxPerf).
- Rilis dikemas dengan R8 (minify + shrink + obfuscate) + mapping privat. Hanya format .Xsave.
- Cek: javac 0 error (257 kelas), JVM 20/20, E2E save asli OK, backend 106/106. APK belum dibangun di sini.

## 21 Dec 2026 — KeeyX-Update consolidation checkpoint

**Target branch:** `KeeyX-Update`  
**Protected branch:** `main` — not modified.  
**UI decision:** full UI redesign is deferred until the feature migration and functional audit are stable. Do not spend this phase polishing the current UI or replacing it with another partial design.

### Changes recorded on KeeyX-Update
- Registered backend migrations `037_all_rank_monthly_leaderboard.sql` and `038_all_rank_profiles.sql`.
- Added All Rank profile/queue integration and Android API methods for saving a profile and joining All Rank.
- Kept All Rank matchmaking separate from scheduled Online League fixtures through `queue_mode`.
- Added the All Rank GM match-entry constant (10,000,000 GM), reward calculation helper, and unit test coverage.
- Set the draw reward to 10,000,000 GM to match the current project rule; win reward remains 15,000,000 GM.
- Added PHASE355/356 native 3D and PES18 CPK coverage notes.

### Verification status — do not overstate
- GitHub source-file reads confirmed the listed files and symbols exist on `KeeyX-Update`.
- A workflow run was not returned for the latest GM test commit; no successful CI/build is claimed.
- Android Gradle build and device regression tests remain unverified.
- The All Rank backend transplant still needs full integration review, including transaction/ledger behavior and database clean-install tests.
- The full branch inventory has been compared in groups, but not every branch's unique content has been fully reviewed or ported. No audited branch has been deleted.

### Remaining migration work (priority order)
1. Finish branch-by-branch audit and selectively port only compatible unique changes into `KeeyX-Update`; never merge a divergent branch wholesale without reviewing its files.
2. Inspect all `baseline/legacy-hybrid` reference files and record feature parity gaps. Treat legacy HTML/JavaScript/WebView as read-only behavioral reference; active UI must be native Android Java.
3. Complete email login/cloud career sync integration. The source branch's migration number conflicts with the target history; assign a fresh migration number and reconcile its API/schema/tests before porting. Preserve the strict `.Xsave` contract.
4. Audit native music service, equalizer, output routing, floating overlay, playlist and in-app/out-of-app state synchronization. Avoid regressing newer target implementations with stale branch copies.
5. Audit Online League, All Rank, wallet, VIP and GM ledger for atomicity, idempotency, schedule and reward consistency.
6. Audit PES18 CPK/asset inventory, FMDL/SKL decoding and native 3D gates. Do not alter original assets or claim a validated GLB until decoder and hierarchy checks pass.
7. Run backend tests, clean PostgreSQL migration tests, Android Gradle CI and device regression tests when the environment/workflows are available.
8. Only after all unique changes are ported and verification is complete, prepare obsolete branches for deletion. Branch deletion is not yet performed.

### Save-format rule
- `.Xsave` is the supported career-save format.
- Renaming an `.imlsave` file to `.Xsave` must not make it valid.
- Keep import/export, encryption/password validation and round-trip tests aligned with the strict `.Xsave` contract. Do not reintroduce legacy `.imlsave` acceptance.

### UI redesign gate
The current UI is temporary during migration. After feature parity, backend/data integrity and build/device checks are stable, redesign the complete UI as one coherent native Android Java experience. Preserve gameplay and data behavior; do not remove features during the redesign.


## 21 Desember 2026 — Perbaikan uji integrasi All Rank
- Audit menemukan batas ekstraksi fungsi pada `backend/test/all-rank-standalone-profile.test.mjs` masih mencari deklarasi `async function allRankLeaderboard`, padahal handler yang ada dideklarasikan `function allRankLeaderboard`. Ini membuat rentang pemeriksaan handler hasil All Rank tidak valid.
- Batas tes diperbaiki agar menunjuk deklarasi fungsi yang benar. Perubahan dicatat pada commit `ab41fd1621ac856dba25bc0e9aa75df85fd8b9ca`.
- Kebijakan biaya yang ditemukan di implementasi: pendaftaran Online League membayar 25 juta GM per musim; pertandingan terjadwal liga dibebaskan dari biaya matchmaking 10 juta GM dan hadiah matchmaking All Rank. Biaya 10 juta serta hadiah menang/seri berlaku pada pertandingan ad-hoc All Rank. Tetap perlu verifikasi tes backend dan transaksi pada database bersih sebelum dinyatakan lulus.
- Tidak ada perubahan pada `main`; UI redesign tetap ditunda.


## Koreksi aturan hadiah seri — 21 Desember 2026
- Konfirmasi terbaru: hadiah seri All Rank adalah **7.500.000 GM**, bukan 10.000.000 GM. Nilai konstanta dan tes terkait diperbarui di `KeeyX-Update`.


## 21 Desember 2026 — Tingkat hadiah All Rank 10–100 juta GM
- Menambahkan pilihan tingkat 10, 20, 30, ... hingga 100 juta GM.
- Matchmaking All Rank tetap satu antrean lintas tingkat; tingkat lawan tidak harus sama.
- Tingkat hadiah disimpan terpisah untuk masing-masing pemain pada antrean dan pertandingan. Hadiah dihitung dari tingkat pemain sendiri: menang 1,5× tingkat; seri 0,75× tingkat; kalah 0.
- Tingkat hadiah tidak dipotong dari saldo dan tidak mengubah biaya matchmaking tetap 10 juta GM yang sudah ada. Biaya matchmaking tersebut tetap dibebankan sesuai aturan lama; perubahan ini hanya menskalakan hadiah.
- Migrasi baru: 039_all_rank_reward_tiers.sql. Tes unit diperluas untuk semua rentang dan pasangan tingkat berbeda.
- Belum diklaim lulus CI atau clean-install PostgreSQL; perlu menjalankan tes backend dan validasi migrasi. Branch main tidak disentuh.


## 21 Desember 2026 — Integrasi tier hadiah AllRank ke API native
- `NativeOnlineApiClient.joinAllRank(..., rewardTierGm)` kini mengirim `reward_tier_gm` ke endpoint matchmaking.
- Tier native divalidasi 10–100 juta GM dengan kelipatan 10 juta; nilai di luar rentang ditolak sebelum request.
- Overload lama tetap tersedia dan memakai tier bawaan 10 juta GM agar pemanggil lama kompatibel.
- Tier hadiah adalah pengali hadiah; biaya matchmaking 10 juta GM tetap terpisah dan dikelola server. Antrean tetap lintas-tier.
- Belum ada selector UI yang dihubungkan; UI memang ditunda untuk rombak total. Build Android dan pengujian perangkat belum dijalankan pada checkpoint ini.


## 21 Desember 2026 — Kontrak cloud .Xsave diperketat
- Validator backend cloud sekarang hanya menerima GZIP password-free dengan envelope `keeyx-career-save`, schema envelope tepat 1, dan object `career.sourceSave` yang valid.
- Payload legacy `73ml-save` polos yang hanya diganti ekstensi atau di-GZIP tanpa envelope ditolak; envelope dengan versi tidak didukung juga ditolak.
- Menambahkan tes regresi untuk dua kasus penolakan tersebut. Ini hanya untuk Cloud Sync karier offline; Online Match/AllRank/Online League tetap server-authoritative dan tidak mengimpor .Xsave.
- Implementasi di-port selektif dari branch strict-import; tidak melakukan merge branch yang divergen. Build/tes belum diklaim lulus.


## 21 Desember 2026 — Jalur impor dan restore .Xsave dipisahkan
- Impor file eksternal Android sekarang memakai `SaveFileCodec.readXsave()`; GZIP tanpa envelope KeeyX, JSON legacy yang hanya diganti ekstensi, dan container password lama ditolak.
- Pemulihan Cloud Sync juga memakai `readXsave()`, sejalan dengan validator server yang mensyaratkan envelope password-free.
- Autosave internal dan slot privat tetap memakai `read()` agar format internal/legacy dapat dipulihkan; pembuatan karier baru juga tetap menggunakan parser internal.
- Ditambahkan tes codec untuk penerimaan envelope sah serta penolakan legacy raw, legacy GZIP, dan container password lama. Belum ada klaim build/tes lolos.


## 21 Desember 2026 — Audit ekspor dan autosave
- Jalur ekspor file menggunakan `SaveFileCodec.write(document, output)`: menghasilkan GZIP dari `jsonForExport()`, tanpa password, dan nama dokumen `KeeyX-save.Xsave`.
- Cloud Upload menggunakan `toGzipBytes(document)`, yang juga membungkus data melalui `jsonForExport()`; pasangan Cloud Restore sudah menggunakan strict `readXsave()`.
- Autosave sesi bukan file ekspor: snapshot privat ditulis melalui `NativeAutosaveCodec.write()` dan dipulihkan melalui parser internal `read()`. Migrasi autosave gzip lama juga tetap internal.
- Setelah ekspor sukses, autosave dibersihkan dan status dokumen ditandai exported; jika ekspor gagal, callback sukses tidak dijalankan.
- Backup karier otomatis dipanggil melalui `host.career().backup()/restoreBackup()`; implementasi penyimpanan backup belum berhasil dipastikan dari file yang diperiksa, sehingga belum diubah atau diklaim tervalidasi.
- Tidak ditemukan kebutuhan mengubah writer ekspor/Cloud pada audit ini. Build dan tes belum dijalankan.


## 21 Desember 2026 — Backup karier otomatis
- `CareerScreens.backup(reason)` membuat snapshot privat GZIP dari `SaveFileCodec.toGzipBytes(host.save())`, menyimpan maksimal tiga file terbaru di direktori internal aplikasi, dan mencoba memperbarui slot internal `KxMlEntry.AUTO`.
- File snapshot GZIP berisi envelope ekspor KeeyX, sehingga `restoreBackup()` kini memakai `SaveFileCodec.readXsave()` alih-alih parser kompatibilitas umum. Ini mencegah backup internal menjadi jalur penerimaan payload legacy yang tidak sah sebagai Xsave.
- Slot `KxMlEntry.AUTO` adalah jalur terpisah; implementasi slot belum diubah dalam langkah ini.
- Build dan tes Android belum dijalankan.


## 21 Desember 2026 — Validasi slot Master League
- `KxMlEntry.writeSlot()` dan AUTO/PRE memakai `SaveFileCodec.toGzipBytes()`, sehingga isi slot adalah GZIP envelope KeeyX (format sama dengan hasil ekspor, tetapi disimpan privat di direktori aplikasi).
- Jalur `loadSlot()` kini menggunakan `readXsave()` untuk semua slot bernomor, AUTO, dan PRE. File slot yang rusak atau bukan envelope KeeyX ditolak; tidak ada fallback menerima payload legacy hanya karena ekstensi/kompresinya cocok.
- Autosave sesi terenkripsi Android Keystore tetap terpisah melalui `NativeAutosaveCodec`.
- Build dan tes belum dijalankan.


## 21 Desember 2026 — Migrasi slot lama tanpa melonggarkan import
- Pemuatan slot privat mencoba strict `readXsave()` lebih dulu. Jika gagal, parser kompatibilitas hanya diterima bila hasilnya benar-benar bare legacy `73ml-save` (ditandai `SaveDocument.isLegacySource()`).
- Slot legacy yang berhasil divalidasi langsung ditulis ulang menggunakan `writeSlot()` sebagai envelope KeeyX; slot yang gagal validasi tidak ditimpa. Envelope KeeyX dengan schema rusak tidak boleh lolos melalui fallback legacy.
- Batas pembacaan slot 70 MiB diterapkan sebelum parsing. Jalur impor eksternal tetap strict dan tidak memperoleh fallback legacy ini.
- Belum menjalankan build maupun tes Android.


## 21 Desember 2026 — Penulisan slot atomik
- KxMlEntry.writeSlot() kini menulis payload dan metadata ke file sibling .tmp, melakukan flush() serta FileDescriptor.sync(), lalu mengganti target dengan renameTo() pada direktori/filesystem yang sama.
- File slot lama tidak dibuka dengan mode truncate. Jika penulisan atau penggantian gagal, file tujuan lama dipertahankan; file sementara dibersihkan.
- File data .json.gz dipasang lebih dahulu; metadata kartu dipasang sesudahnya dan diperlakukan sebagai cache. Jika metadata gagal diperbarui, payload slot tetap valid dan metadata dapat dibangun ulang.
- Penulisan writeSlot() diserialkan dalam proses melalui static synchronized. Ini tidak menjadikan dua file (data dan metadata) satu transaksi atomik, tetapi mencegah penulisan slot bersamaan saling menimpa.
- Belum menjalankan build, tes Android, atau uji pemadaman proses/perangkat. Perilaku File.renameTo() tetap perlu diverifikasi pada perangkat Android target.


## 21 Desember 2026 — Pemulihan backup dan metadata slot
- File backup karier kini ditulis melalui temp-file, flush/fsync, lalu rename; backup lama tidak ditruncate sebelum file baru selesai.
- Backup AUTO tidak lagi menyembunyikan kegagalan penulisan slot. Jika salinan utama sudah berhasil tetapi AUTO gagal, pemanggil tetap menerima error agar kegagalan parsial terlihat.
- Rotasi maksimal tiga backup hanya menghitung file .json.gz, bukan file sementara. Restore memeriksa backup dari yang terbaru dan melewati file yang gagal dibaca strict, lalu memakai kandidat valid berikutnya.
- Kartu slot tidak lagi menganggap slot kosong saat file payload ada tetapi metadata hilang/rusak/terlalu besar/terpotong. Slot ditampilkan sebagai data tersimpan dengan ringkasan placeholder, agar pengguna tidak tanpa sadar menimpa data.
- Metadata dibatasi 16 KiB saat dibaca. Ringkasan placeholder belum direkonstruksi otomatis dari payload; pemuatan slot tetap memvalidasi payload melalui reader strict/legacy yang sudah diaudit.
- Build, tes Android, dan uji kerusakan file/pemadaman proses belum dijalankan.


## 21 Desember 2026 — Audit pemulihan autosave setelah aplikasi berhenti
- Autosave sesi terenkripsi ditulis ke session.tmp, di-flush/fsync oleh NativeAutosaveCodec, lalu dipindahkan ke session.Xsave di bawah lock dan pemeriksaan generation. Clear/export yang lebih baru membatalkan snapshot worker lama.
- Restore kini mencoba autosave terenkripsi lebih dahulu, tetapi jika file rusak atau kunci Android Keystore tidak tersedia, ia mencoba session.json.gz legacy sebelum menyatakan pemulihan gagal. File sumber tidak dihapus selama percobaan restore.
- Setelah restore legacy, dokumen ditandai dirty agar dapat diekspor ke .Xsave; autosave terenkripsi akan dibuat lagi pada siklus autosave berikutnya.
- Batas ukuran dan autentikasi AES-GCM tetap diterapkan oleh NativeAutosaveCodec. File autosave internal bukan format .Xsave portabel.
- Belum ada uji proses dimatikan paksa, kehilangan daya, Keystore reset, atau build/tes perangkat. Autosave berkala berjalan tiap 45 detik dan onStop memicu snapshot asynchronous; penghentian proses sebelum worker selesai masih dapat kehilangan perubahan sejak snapshot sukses terakhir.


## 21 Desember 2026 — Autosave dipicu perubahan data
- SaveDocument kini menyediakan dirty listener yang dipanggil setiap markDirty(). MainActivity memasang listener pada dokumen karier aktif dan menjadwalkan autosave debounce 1,5 detik, tanpa menunggu interval berkala 45 detik.
- Listener dokumen sebelumnya dilepas saat karier aktif diganti untuk menghindari callback tertinggal.
- Jika perubahan baru terjadi ketika worker sedang menulis snapshot, atau penulisan gagal, autosave dijadwalkan ulang (1,2 detik setelah snapshot lama sukses; 5 detik setelah gagal). Interval 45 detik tetap menjadi pemeriksaan cadangan.
- Pemicu ini bergantung pada seluruh jalur mutasi memanggil markDirty() setelah mengubah data; mutasi langsung ke JSONObject tanpa markDirty tetap tidak terdeteksi. Audit pemanggil markDirty secara menyeluruh dan uji runtime masih diperlukan.
- Build, tes unit, force-stop, dan power-loss belum dijalankan.


## 21 Desember 2026 — Pemicu autosave dari perubahan karier
- SaveDocument memiliki dirty listener; MainActivity memasang listener pada dokumen aktif dan menjadwalkan snapshot debounce 1,5 detik setelah markDirty(), selain interval periodik 45 detik dan onStop.
- Jika snapshot worker sedang berjalan ketika perubahan baru masuk, penyelesaian worker menjadwalkan snapshot lanjutan. Kegagalan I/O dijadwalkan ulang setelah 5 detik.
- Audit pemanggil pada NativeCareerRepository menunjukkan jalur commit meta, tulis pemain, statistik, umur/musim, squad, dan riwayat memakai SaveIntegrity.mark(), yang berakhir pada document.markDirty(). NativeSaveRepository juga memakai SaveIntegrity.mark() pada penulisan squad/pemain. GameScreens memiliki satu jalur transaksi langsung yang memanggil doc.markDirty() setelah commit; restore backup juga menandai dirty.
- Perubahan non-karier seperti TacticsStore, preferensi tema, musik, dan mod file tidak termasuk autosave karier. Penulisan JSON langsung di luar repository tetap perlu ditinjau bila ditambahkan di masa depan.
- Build/tes dan uji runtime belum dijalankan. Trigger debounce tetap tidak menggantikan backup PRE/AUTO dan ekspor .Xsave.


## 21 Desember 2026 — Isolasi snapshot ekspor dari autosave
- exportSave() kini mengambil JSON snapshot dan changeCount di thread UI sebelum memulai worker. Worker membangun SaveDocument terpisah dari snapshot dan hanya menulis objek terpisah itu; tidak lagi membaca JSONObject karier aktif saat pengguna masih dapat mengubahnya.
- Setelah ekspor sukses, dokumen aktif ditandai exported dan autosave dibersihkan hanya jika dokumen yang sama belum berubah sejak snapshot. Jika ada perubahan baru, autosave tidak dihapus dan snapshot terbaru dijadwalkan segera.
- Jika ekspor gagal, status exported dan autosave tidak disentuh. Ini menjaga perubahan lokal tetap tersedia untuk pemulihan.
- Batas: ekspor tetap menulis ke URI tujuan yang dipilih pengguna; bila proses gagal di tengah penulisan, perilaku atomik penyedia dokumen bergantung pada DocumentProvider. Pengguna perlu memakai file .Xsave hasil ekspor yang selesai/terkonfirmasi.
- Build, tes concurrent mutation/export, dan uji perangkat belum dilakukan.


## 21 Desember 2026 — Isolasi autosave saat pergantian dokumen
- Saat `loadSaveDocument()` mengganti dokumen aktif, generasi autosave dinaikkan dan file autosave sesi sebelumnya beserta temp/legacy dihapus di bawah `autosaveFileLock`. Worker lama yang belum commit akan gagal pada pemeriksaan generasi.
- Setelah dokumen baru dipasang, listener dirty dipasang ulang dan autosave dijadwalkan jika dokumen baru memiliki perubahan belum diekspor.
- Penyelesaian worker lama kini memeriksa dokumen aktif saat itu; jika sesi baru dirty, worker menjadwalkan autosave sesi baru setelah slot worker dilepas. Ini mencegah snapshot lama tertinggal atau sesi baru tidak pernah tersimpan.
- Batas: pergantian dokumen tetap mengganti sesi autosave tunggal aplikasi; tidak menyimpan beberapa sesi terpisah. Build dan uji race pergantian dokumen saat worker menulis belum dijalankan.


## 21 Desember 2026 — Audit force-stop dan pemulihan autosave
- `NativeAutosaveCodec.write()` menulis ke file sementara, melakukan `flush()` dan `FileDescriptor.sync()`. `MainActivity.autosaveNow()` baru mengganti `session.Xsave` setelah penulisan selesai, memakai `ATOMIC_MOVE` bila tersedia dan fallback `Files.move(..., REPLACE_EXISTING)` bila tidak didukung.
- Pemulihan hanya membaca `session.Xsave` terenkripsi atau fallback `session.json.gz`; `session.tmp` tidak pernah dianggap sebagai save yang sah. Karena itu temp yang terpotong akibat proses mati tidak dipulihkan sebagai karier.
- Timestamp preferensi ditulis setelah file utama dipindahkan. Jika proses mati setelah pemindahan tetapi sebelum preferensi tersimpan, pemulihan memakai `lastModified()` file sebagai fallback.
- `onStop()` memanggil autosave, tetapi pekerjaan dilakukan asynchronous. Android dapat menghentikan proses sebelum worker selesai; perubahan sejak snapshot terakhir masih berisiko hilang pada force-stop atau process kill yang sangat cepat. Tidak ada jaminan bahwa callback lifecycle memberi waktu worker selesai.
- Tidak menambahkan klaim bahwa force-stop menjamin snapshot terakhir tersimpan. Pengujian force-stop/perangkat dan build belum dijalankan. Perbaikan lanjutan yang benar-benar menjamin durability memerlukan desain persistensi/lifecycle yang lebih kuat, bukan sekadar mengandalkan `onStop()`.


## 21 Desember 2026 — Pemulihan saat penggantian autosave terputus
- Penggantian autosave kini mengamankan `session.Xsave` sebelumnya sebagai `session.previous` sebelum memasang snapshot baru. Jalur move memakai atomic move bila tersedia; fallback memakai rename pada direktori yang sama.
- Jika pemasangan snapshot baru gagal, kode mencoba mengembalikan file sebelumnya. Saat aplikasi menawarkan pemulihan, `recoverInterruptedAutosaveSwap()` memulihkan `session.previous` bila target utama tidak ada; bila target utama sudah ada, target utama dipertahankan dan backup dibersihkan.
- Ini menutup celah khusus crash di antara pemindahan file lama dan pemasangan file baru. Tidak menjamin perubahan yang belum sempat disnapshot/ditulis ketika force-stop terjadi; autosave worker tetap asynchronous.
- Build, uji unit, dan uji force-stop fisik belum dijalankan.


## 21 Desember 2026 — Validasi session.previous sebelum recovery
- Pemulihan startup kini memvalidasi kandidat pada `AUTOSAVE_EXECUTOR`, bukan main/UI thread.
- Kandidat terenkripsi harus lolos pembacaan AES-GCM Android Keystore, dekompresi gzip, dan parser strict `SaveFileCodec.readXsave()` termasuk envelope dan `career.sourceSave`.
- Jika target utama valid, target diprioritaskan dan `session.previous` baru dibuang setelah validasi. Jika target tidak valid tetapi backup valid, target rusak dipindahkan ke `session.invalid` sementara backup dipulihkan. Jika backup tidak valid, backup tidak dipasang sebagai save aktif.
- Hasil validasi diteruskan ke UI agar file besar tidak didekripsi/diparse ulang saat menampilkan dialog. File legacy `session.json.gz` tetap memakai jalur fallback lama saat pemulihan.
- Build, unit test, dan uji force-stop belum dijalankan; CI belum menunjukkan workflow untuk commit ini.


## KOREKSI PENTING — All Rank memakai TARUHAN 10–100 juta GM (21 Desember 2026)

Bagian terdahulu yang menyebut 10–100 juta sebagai tier hadiah dan biaya tetap 10 juta terpisah **DIBATALKAN / SUDAH TIDAK BERLAKU**. Interpretasi itu keliru. Aturan yang benar:
- Setiap pemain memilih taruhan sendiri: 10, 20, 30, ... hingga 100 juta GM.
- Saldo masing-masing pemain didebit sebesar taruhan pilihannya saat match All Rank terbentuk. Tidak ada biaya 10 juta tambahan di luar taruhan.
- Payout bruto: menang = 1,5× taruhan pemain; seri = 0,75× taruhan masing-masing pemain; kalah = 0. Karena taruhan sudah didebit, perubahan saldo bersih: menang +0,5× taruhan; seri −0,25× taruhan; kalah −1× taruhan.
- Matchmaking tetap satu antrean lintas-nominal: pemain taruhan 10 juta dapat bertemu pemain taruhan 100 juta. Debit dan payout masing-masing dihitung dari taruhan pemain itu sendiri; nominal lawan tidak mengubahnya.
- Tidak ada biaya pendaftaran global atau biaya masuk musim untuk All Rank. Biaya 25 juta GM/musim hanya milik Online League dan tetap terpisah.
- Fixture Online League terjadwal tetap tidak terkena debit taruhan All Rank maupun payout All Rank.

### Implementasi koreksi di KeeyX-Update
- backend/src/gm-ledger.mjs: kalkulasi payout menerima stake per sisi dan mengalikan payout dasar menang 15 juta / seri 7,5 juta dari taruhan dasar 10 juta.
- backend/src/server.js: antrean menyimpan stake_gm; record match menyimpan home_stake_gm dan away_stake_gm; kedua saldo didebit sebesar taruhan masing-masing dalam satu transaksi; settlement menggunakan stake tersimpan.
- backend/migrations/040_all_rank_stakes.sql: menambah kolom stake dan memindahkan nilai antrean/match tertunda dari kolom lama migration 039 agar data pending tidak kehilangan pilihan nominal. Migration 039 dipertahankan sebagai sejarah, tidak ditulis ulang.
- NativeOnlineApiClient.joinAllRank(..., stakeGm): mengirim stake_gm dan memvalidasi nominal 10–100 juta.
- Tes sumber-level All Rank diperbarui dan tes unit settlement ditambahkan.
- **Status verifikasi:** source telah diperbarui; tes backend, penerapan migrasi pada PostgreSQL bersih/produksi, CI, Android Gradle build, dan uji perangkat masih BELUM DIJALANKAN / BELUM DIVERIFIKASI. Jangan anggap fitur siap produksi sebelum seluruh validasi tersebut lulus.
- Target kerja tetap KeeyX-Update; main tidak disentuh. Tidak ada branch yang dihapus.


### Kompatibilitas pertandingan yang sudah berjalan sebelum koreksi
- Match All Rank berstatus pending yang dibuat oleh implementasi lama sudah didebit dengan biaya tetap 10 juta GM. Agar hasilnya tidak berubah mendadak atau membayar berdasarkan stake yang belum pernah dipotong, migration 040 menandai record lama dengan all_rank_stake_settlement=false.
- Match baru yang dibuat sesudah rollout menyimpan all_rank_stake_settlement=true; debit dan payout memakai home_stake_gm / away_stake_gm. Record lama yang masih pending tetap memakai kolom reward_tier lama untuk menyelesaikan aturan sebelumnya. Fixture liga tetap tidak menerima payout All Rank.
- Migration 040 memakai marker keeyx_migration_history karena runner mengulang rangkaian SQL. Nilai antrean/match lama disalin satu kali; pemilihan taruhan baru tidak akan tertimpa oleh pengulangan migration.


### Verifikasi CI koreksi All Rank — 21 Desember 2026
- Workflow Backend tests run #76, commit kode yang diuji `8ad0791289ff1f334ecf45646284b036a6bef2fa`, selesai **SUCCESS**: 201/201 tes Node backend lulus.
- Job PostgreSQL 16 clean-install juga **SUCCESS**: seluruh rantai migration dari database kosong berhasil diterapkan, termasuk migration 040, lalu pemeriksaan schema stake dan flag settlement lulus.
- Dua run lebih awal pada revisi antara sempat gagal karena tes lama masih memakai nama tier/biaya lama; tes tersebut diperbarui. Jangan memakai status run lama sebagai status akhir.
- Ini memverifikasi backend + migrasi pada clean database. Android Gradle build, uji perangkat, dan validasi debit/payout terhadap akun produksi masih belum dilakukan. `main` tidak disentuh.


### Integrasi UI Native All Rank — 21 Desember 2026
- Tab KeeyX Online sekarang memuat panel All Rank mandiri: pilih klub dari katalog resmi server, simpan profil roster resmi, muat ulang profil, dan mulai matchmaking tanpa bergantung pada membership Online League atau save `.Xsave`.
- Endpoint terautentikasi `GET /v1/online/all-rank/profile` mengembalikan snapshot roster 30 pemain milik akun tersebut saja; klien native menyediakan `allRankProfile(token)`.
- UI menyediakan pemilihan tepat 11 starter dan 13 cadangan dari 30 pemain resmi, kemudian pilihan taruhan 10–100 juta GM. Pencarian lawan memakai `joinAllRank(..., stakeGm)`; antrean server tetap lintas-nominal.
- Match hasil simulasi dikirim melalui endpoint result server; settlement GM tetap server-authoritative. Saat menunggu, pembatalan/timeout meninggalkan antrean dan tidak memotong taruhan.
- Verifikasi backend untuk endpoint dan kontrak UI: workflow Backend tests run #79 (`81f5f26e6ffa188bb5867434355f4eff5d43e853`) lulus 201 tes Node dan PostgreSQL 16 clean-install.
- Pemeriksaan native pertama berhasil mengompilasi Java, tetapi menemukan regresi tes lama pada `AutosaveFileTransactionTest.failedInstallRestoresValidPreviousToTarget`. Perbaikannya: transaksi kini menandai backup hasil rotasi target valid sehingga dipulihkan saat instalasi file baru gagal. Native unit tests dan build APK sedang dijalankan ulang pada commit `5a1f2938110d53a83eca342f0de2736942db9ad6`; hasil akhirnya belum dinyatakan sampai CI selesai.
- Target tetap `KeeyX-Update`; `main` tidak disentuh.


### Validasi native dan APK All Rank — hasil build KeeyX #360
- Workflow `Build KeeyX` run #360 pada commit kode `5a1f2938110d53a83eca342f0de2736942db9ad6` berstatus **SUCCESS**.
- Unit test Android di dalam workflow build: **SUCCESS**; task `:app:assembleRelease`: **SUCCESS**; verifikasi tanda tangan APK release: **SUCCESS**; artefak berhasil diunggah.
- Artefak: `KeeyX-1.0.0`, ukuran 60,405,671 byte, SHA-256 `27886d74689bb0cf62030678b73f97cf4d7d324176ff8adba3b5c9266086b687`, artifact ID `17424829490` (retensi sampai 21 Maret 2027). Unduh melalui halaman GitHub Actions run #360.
- Native unit test workflow run #1071 pada HEAD dokumentasi terbaru telah menyelesaikan unit test dengan **SUCCESS** dan sedang melanjutkan compile debug APK serta tes backend `.Xsave`; langkah tersebut belum saya klaim selesai.
- Build release yang sukses memakai source code All Rank UI dan perbaikan rollback autosave pada commit `5a1f293...`; update setelahnya hanya memperbarui catatan proyek.


## 21 Dec 2026 — Black Titanium UI direction and Home portrait update
- KeeyX default palette updated to solid Black Titanium with platinum/silver and champagne-gold accents; Free stays neutral while club palette customization remains VIP-only.
- Music overlay/bubble/model fallback colors aligned to the same palette; a Minimal music-disc visual model was added alongside existing Vinyl, Deck, Reel, CD and Spectrum models.
- Volume accent control now exposes follow artwork, KeeyX theme, or a selectable custom color palette (Silver, Champagne Gold, Graphite, Emerald, Crimson, Platinum).
- Home hero portrait now selects a random player from the current career roster (not the captain), uses the player's saved PESDB card identity for the real portrait, and retains the selected random player across UI refreshes.
- Existing playback/playlist/equalizer/lyrics/overlay behaviors are intended to remain intact; device-level verification is still required.
- Validation: Native unit workflow run #1083 passed JVM unit tests, debug APK compilation, and cloud `.Xsave` backend validation. Release build workflow #367 completed successfully for the preceding matching UI commit; later refinements (including the random-player portrait and final palette defaults) have new CI runs in progress and are not yet certified. `main` remains untouched.


## 21 Dec 2026 — Pre-match lineup UI stage 1
- Added a native pre-kick-off lineup preview to the shared match-entry flow, covering All Rank, Online simulation, and local matches that pass through `watchLocal`.
- Preview shows both clubs' starting XI in a vertically scrollable mobile layout, with player name, position, displayed CA, and a portrait lookup using the numeric card/PESDB identity when present. Missing portraits retain the existing safe PlayerPhotoView fallback.
- Match simulation/rendering starts only after the user taps “MULAI PERTANDINGAN”; match engine and settlement logic are unchanged.
- This is stage 1: opponent photo resolution depends on the identity fields supplied in the opponent match payload and the locally available PESDB/photo pack. Confirm exact online opponent card mapping and device layout in the next audit. No 3D renderer work has started.
- Validation: source changes committed, but CI/build and device verification are not yet confirmed. `main` remains untouched.


## 21 Dec 2026 — Pre-match lineup UI polish
- Commit `33d110c`: refined the home/away lineup headers with side labels, club names, player-count pills, and dividers for improved mobile scanability.
- Presentation-only change; match selection, simulation, result reporting, and settlement logic are unchanged.
- Build, unit tests, and device layout verification for this commit remain pending. `main` remains untouched.


## 21 Dec 2026 — Master League player portrait identity sync
- Commits `29bf078` and `596cd55`: bench-list portraits and the player-detail profile now set the explicit `_pesdb_card_id` before `setCard()` starts asynchronous photo loading, matching the existing squad-card order.
- This prevents the photo loader from starting without the provider identity; if no valid local/provider portrait exists, the existing safe avatar fallback remains.
- No player data, roster selection, or gameplay rules changed. Build, unit tests, and device verification are pending. `main` remains untouched.
