# KeeyX Native — Checkpoint 18 Desember 2026 (audit lanjutan)

## Status acuan terbaru
- Repository: `keeyx666/Native-Project`.
- Branch kerja: `feature/ml-index-ui`.
- PR #4 (`Unify Master League UI with index layout`) masih terbuka; branch saat audit 21 commit di depan `main`, 0 di belakang.
- Build APK #118: run `50238616433`, commit `c89a7b7a50c1de11670ef1cf063202ad0f4e143d`, hasil `success`, artifact `KeeyX-1.0.0` sekitar 20.4 MB. Commit build tersebut hanya mengubah `MainActivity.java` (animasi kaset dari status player).
- Catatan penting: langkah unit test pada build #118 berstatus `skipped`; keberhasilan assemble/sign bukan bukti semua fitur bekerja.
- Perbaikan proses QA: `.github/workflows/build-native.yml` kini mengaktifkan unit test secara default. Commit perubahan: `74f8f453ec6e4241c9e9e9751ee5e0dcc16ebbd6`. PR validation run #15 (`50239624204`) dipicu untuk commit ini dan perlu ditunggu hasil akhirnya.

## Temuan audit yang harus ditindaklanjuti
1. Home Native menampilkan layar awal bila belum ada save aktif. Layar itu menyediakan `Pilih file .Xsave` dan `Karier baru`; fitur karier lain baru terbuka setelah save/karier dimuat.
2. Alur `Karier baru` meminta liga, klub, dan nama pelatih. Jika tidak ada save sumber dengan data dunia/pemain asli, pesan implementasinya menyatakan pemain akan dibuat oleh KeeyX, bukan roster eFootball resmi. Ini belum memenuhi kebutuhan skuad resmi yang pernah diminta; jangan klaim roster resmi tersedia sebelum sumber data resmi terintegrasi dan diuji.
3. Dashboard Online League memerlukan akun KeeyX, sesi token, dan backend API yang dikonfigurasi. Tanpa konfigurasi tersebut, pendaftaran/fitur server tidak dapat berfungsi penuh. Periksa GitHub Actions variables/secrets dan backend sebelum menyatakan Online League siap.
4. Master League dirender native melalui `KxMasterLeague` dan `GameScreens`; UI Native ada di source, tetapi uji visual/interaksi pada perangkat masih wajib.
5. `.Xsave` codec dan VIP offline code ada di source. Uji impor/ekspor, restore, entitlement Free/VIP, dan kompatibilitas wajib dilakukan dengan save uji sebelum rilis.
6. Optimasi performa belum dinyatakan selesai. Perlu profiling di perangkat target: waktu cold start, frame drops saat navigasi, penggunaan heap/bitmap, kerja background, serta waktu render daftar pemain/klasemen. Jangan mengurangi fitur untuk mengejar performa.


### Temuan spesifik skuad (perlu perbaikan lintas modul)
- `NewCareer.java` saat ini mendefinisikan `SQUAD_POS` sebanyak 25 entri: 11 starter, 12 cadangan, 2 di luar susunan. Ini tidak sama dengan spesifikasi pengguna: total 30 pemain, 24 pemain matchday (11 starter + 13 cadangan), dan 6 di luar matchday.
- `realSquad()` membatasi sumber pemain asli maksimal 30, tetapi `build()` hanya memakai skuad asli bila tersedia minimal 16 pemain; selain itu ia membuat skuad sintetis. Label alur karier baru juga menyebut pemain dibuat KeeyX bila tidak ada save sumber.
- Perbaikan harus menyelaraskan model skuad, layar susunan, daftar cadangan, validasi matchday, simulasi pertandingan, dan tes. Jangan hanya mengganti konstanta `SQUAD_SIZE`; telusuri semua batas slot 23/25 di modul terkait dan tambahkan tes 30/24 sebelum build.


### Implementasi skuad 30 / matchday 24 (source sudah diubah, CI masih berjalan)
- `NewCareer.SQUAD_POS` kini berisi 30 posisi: 11 starter, 13 cadangan matchday (slot 11–23), dan 6 reserve di luar matchday (slot 24–29).
- Save karier baru menandai hanya slot 0–23 sebagai matchday; slot 24–29 disimpan sebagai reserve (`255`).
- `MatchDay.benchIndexes()` mengambil 13 pemain cadangan (slot 11–23).
- Layar susunan dan pemilih slot Master League kini menyediakan 24 slot matchday; daftar pemain memberi label reserve di luar 24.
- `NativeSquadRepository.MAX_MATCH_SQUAD` menjadi 24 dan menolak slot 24 ke atas.
- Tes diperbarui untuk memeriksa 30 pemain, 11 starter, 13 cadangan, total 24 pemain matchday, dan batas slot repository.
- Mode karier produksi sekarang mengaktifkan `requireOfficialSquads`: semua klub pada liga pilihan harus punya minimal 30 pemain dari `iml_world_v1`; jika tidak, pembuatan karier ditolak dan tidak mengarang roster sintetis. Tes generator lama tetap dapat memakai fixture sintetis secara eksplisit karena opsi tersebut default false.
- Penting: validasi data sumber masih bergantung pada save resmi yang dimuat pengguna. File `squad_registry.json` yang ada berisi 1.750 ID pemain tetapi nama pemain belum dipetakan/terverifikasi; itu belum bisa dipakai sebagai roster resmi mandiri.

### Temuan CI selama perubahan
- Run #18 (commit `153931de`) gagal karena tes lama masih mengharapkan 12 cadangan setelah aturan diubah menjadi 13; tes tersebut kemudian diperbarui di commit `f613a742`.
- Run #18 juga mengungkap bug terpisah: `SaveGuard.problem()` menerima schema yang hilang. Sudah diperbaiki agar schema tak dikenal ditolak dengan alasan yang benar pada commit `d56e1f67`.
- Build #118 tetap bukan bukti untuk perubahan ini; run validasi baru yang mencakup seluruh commit terbaru harus selesai lulus sebelum APK baru dibuat/dipasang.

## Urutan kerja berikutnya
- Tunggu dan periksa hasil PR validation #15 (unit test + assembleDebug).
- Audit serta lengkapi onboarding/karier baru agar kebutuhan roster resmi, 30 pemain skuad dan 24 pemain matchday dipenuhi dengan sumber data yang benar.
- Audit konfigurasi dan alur Online League server-side.
- Profiling performa dan perbaikan terukur; jangan melakukan optimasi spekulatif.
- Verifikasi seluruh halaman Home dan Master League, tombol, VIP/Free, musik/volume, dan `.Xsave` di perangkat Android.
- Setelah semua tes lulus, build APK baru dari commit yang tercatat dan uji APK itu di perangkat. Siapkan ZIP proyek dan catatan rilis setelah validasi final.

## Aturan klaim
Jangan menyebut fitur selesai hanya karena file/class ada atau build sukses. Catat status tiap fitur sebagai: source tersedia, terhubung ke UI, diuji unit, diuji perangkat, atau belum tersedia. Catat commit, branch, run Actions, hasil tes, dan blocker setiap checkpoint.

---

# KeeyX Native — Checkpoint 13 Desember 2026

## Build entry
GitHub Actions workflow aktif: `.github/workflows/build-native.yml` (ada di zip ini).
Jalankan melalui Actions → Build KeeyX Native APK. Hasil artefak diberi nama `KeeyX.apk`.

## Yang sudah ada di source Android Native
- Activity dan Android Views tanpa WebView/Capacitor di `app/src/main`.
- Impor/ekspor `.imlsave` melalui Android Storage Access Framework.
- Repository data Native untuk pemain, skuad, rencana karier, klub/liga, keuangan, transfer, dan kontrak.
- Layar Native awal untuk save manager, daftar/edit dasar pemain, skuad, klub/liga, keuangan, pasar transfer, dan ringkasan kontrak.

## Yang belum selesai
Ini **bukan rilis final dan belum 100% feature parity**. Audio/kaset, pengaturan, tema, bahasa, VIP/PRO, editor pemain lengkap, transaksi transfer/kontrak, dan kesetaraan UI/animasi masih perlu dipindahkan dan diuji.
Belum ada klaim build berhasil atau uji perangkat: lingkungan kerja ini tidak menyediakan Gradle/Android SDK.

## Keamanan dan workflow
- Keystore debug tidak disertakan.
- Workflow lama berbasis Capacitor dipindahkan ke `docs/legacy-workflows/` agar tidak keliru dijalankan untuk APK Native.
- Workflow kode PRO lama disimpan sebagai arsip; pastikan private key hanya berada di GitHub Actions Secrets dan jangan pernah commit file private key.
- `index.html` dipertahankan sebagai baseline referensi, bukan sebagai UI APK Native.

## Phase 60 update
- Master League season summary now includes a native cumulative-points trend chart and season club records (single-match goals, biggest win/defeat, unbeaten run).
- Data is read from existing played fixtures only; save schema remains unchanged.
- ZIP integrity checked. Android Gradle build/device validation still pending.

## Phase 61 update
- Schedule screen now includes a compact native season agenda summary (current round, played fixtures, remaining fixtures) derived from the existing saved team schedule.
- Existing calendar tiles and match detail panel are retained; no save schema changes.
- ZIP integrity checked. Android Gradle build/device validation still pending.


## Phase 70 update
- Squad player cards now provide clearer native drag feedback (lift, scale, opacity, haptic cue, settle animation).
- Existing tap-to-swap, long-press detail, and repository-backed slot persistence are retained.
- No save schema changes; music/cassette code untouched.
- ZIP integrity checked; Android Gradle build and on-device validation pending.

## Phase 130 — Native header parity pass
- Header crest moved to the left of the KeeyX identity and enlarged to match the 68px mobile reference in `baseline/legacy-hybrid/index.html`.
- Header actions now use a responsive grid: four columns in portrait and one compact row in landscape, avoiding a single over-wide action strip on narrow phones.
- Header background now follows the reference gradient, lower rounded corners, and theme-derived border; crest remains bound to the active save/club and opens the club screen when tapped.
- No save schema or gameplay logic changed. Android Gradle compilation and on-device visual regression remain required; this phase is not a claim of 100% UI parity.


## Phase 131 — Squad pitch proportion parity
- Native squad pitch portrait aspect updated to 68:100 (height/width 1.47), matching `.gpitch` in `baseline/legacy-hybrid/index.html`.
- Landscape pitch remains compact at 1.12 to preserve the side-by-side squad/bench layout.
- No player data, formation coordinates, save schema, or swap/captain interactions changed.
- Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 132 — Player reserve card parity
- Reworked the Squad reserve list into compact player cards with a portrait-style player tile, player name, position and availability status, overall rating, form grade, and fatigue.
- Kept the existing selection/tap behavior and all player, squad, and save data unchanged.
- Visual QA and Android Gradle compilation still require an Android SDK/device environment.


## Phase 133 — Player profile stat layout
- Player editor hero statistics now use a 2×2 layout (matches, goals, assists, red cards) so labels and values remain readable on narrow phone screens.
- Player identity, photo, rating, CA/PA, editor tabs, and save behavior are unchanged.
- Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 134 — Player editor tab navigation
- Replaced the horizontally scrolling six-tab player editor strip with a responsive 3×2 tab grid so Profil, Posisi, Kemampuan, Skill, Penampilan, and PESDB are all visible together on phone screens.
- Active-tab styling and the existing pane visibility/state behavior are retained; all editor fields remain mounted for the existing save flow.
- No player attributes, PESDB parsing, appearance metadata, or save schema changed. Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 135 — Player ability editor tiles
- Reworked individual player ability controls into theme-aware tiles with a clear attribute label/value header and a full-width slider underneath.
- Kept the same attribute indices, bounds, slider/text synchronization, and existing editor save/PESDB data flow.
- No player stats, calculations, or save schema changed. Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 136 — Player skill chip layout
- Replaced the single-column skill rows with a responsive two-column chip grid in the native player editor.
- Skill names wrap to two lines where needed; remove controls remain individually accessible and update the same in-memory skill list used by the existing save flow.
- Chip backgrounds and borders derive from the active theme colors. Skill IDs, mappings, and save schema are unchanged.
- Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 137 — Attacking/defensive play-style tiles
- Reworked the player editor's playing-style controls into two side-by-side theme-aware tiles for attacking and defensive roles, matching the two-column structure of the HTML reference.
- Added concise role hints while preserving the existing selectors, style IDs, repository update flow, and save schema.
- No gameplay calculations or player data were changed. Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 138 — player appearance editor parity
- Increased the player preview area slightly and added a concise swipe hint for front/back inspection.
- Appearance controls now restore the saved kit, boots, hair, and tattoo selections when the editor opens, and visibly highlight the active choice.
- Changing an option refreshes its selected tile and updates the preview consistently; metadata callback and save schema remain unchanged.
- No gameplay attributes or player identity data were modified. Android Gradle compilation and device visual regression remain unverified in this environment.

## Phase 156 — GLB registry integrity and asset readiness
- 34 packaged GLB assets reopened successfully; see `tools/pes_model/phase156_glb_registry_asset_audit.json`.
- Source model inventory: 127 FMDL, 17 FTEX, 7 SKL.
- Fixed registry behavior so absent player-specific GLBs are not assigned. Static component reference is separately labeled and not treated as a player model.
- Backend tests: 130/130 passed.
- Remaining blockers: verified SKL hierarchy/bind transforms, skinned GLB export, FTEX/material conversion, complete body assembly, native editor/viewer connection, and APK build.
