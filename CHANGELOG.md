## 2026-12-26 — PHASE401 server-authoritative Live and non-Live results

- Added two deterministic server-side result engines: Live Match (`keeyx-live-poisson-v1`) replays the locked team snapshots, nonce seed and ordered `online_live_events`; non-Live matchmaking (`keeyx-poisson-v1`) ports Android `LocalMatch` / `MatchEngine` / `Tactics` / `Stamina` from the locked canonical roster, nonce, tactics and 13-player bench. Both modes ignore client-authored goals/cards/saves. Statistics, GM rewards, standings and All Rank are derived from the server result inside the existing settlement transaction.
- Persisted a versioned HMAC-SHA256 result attestation in `online_match_results` through migration 056. The receipt binds the match ID, engine version, seed, team snapshot digest, event-log digest, score, and goal events. An independent server-only `ONLINE_RESULT_HMAC_KEYRING` and `ONLINE_RESULT_HMAC_ACTIVE_KEY_ID` select the signing key; prior key IDs remain available for historical receipt verification. Live settlement fails closed if the active key is not configured.
- Added completed-result retry handling: the server reloads and verifies the persisted HMAC receipt and returns it without settling rewards or statistics again.
- Android Live Match, All Rank and Online League now request server settlement without sending goals arrays. The client validates receipt score, per-side goal counts, goal minutes, scorer/assist roster membership and seed, then uses server goals/score as authoritative. Live receipt UI updates are posted on the Android main thread. `LocalMatch` accepts all 13 server-canonical substitutes to align client/server simulation.
- Added Java golden-vector, deterministic replay, roster/event forgery rejection, attestation verification, and backend↔Android settlement contract tests. Fixed the player-name sanitizer after CI caught a double-escaped control-character regex.
- Backend tests + PostgreSQL 16 clean install through migration 056: **SUCCESS**, run [51963670958](https://github.com/keeyx666/Native-Project/actions/runs/51963670958). Native unit tests, including actual Java `LocalMatch.resolve()` golden-vector parity, 13-player bench validation, Debug compile, PESDB/Xsave/backend syntax and All Rank checks: **SUCCESS**, run [51963670978](https://github.com/keeyx666/Native-Project/actions/runs/51963670978).
- Isolated capacity staging (PostgreSQL 16 + localhost SMTP sink): **SUCCESS**, run [51958188004](https://github.com/keeyx666/Native-Project/actions/runs/51958188004), artifact `17916276170`. With 1,000 VUs and 10,000 synthetic accounts, pool 10 passed with live-sync p95 324.3 ms, mixed-backend p95 658.4 ms, cloud upload p95 2,528.4 ms, cloud download p95 1,437 ms and OTP full-flow p95 2,664.5 ms. Pool 20 also passed with 308.1 / 615.8 / 2,535.9 / 1,363.2 / 2,565.2 ms respectively. Both had 0 request failures; all capacity/integrity gates passed. The comparison recommends pool 10 because both pass and pool 10 has slightly better cloud-upload p95 while using fewer connections. This is an isolated synthetic benchmark, not production SLO proof.
- Both Live and non-Live server result paths now have source and automated-test coverage. PHASE401 remains partial: two-device Live/non-Live E2E and physical-device tests are NOT TESTED; competitive-save stays fail-closed; player account warning/restriction/suspension/ban/session revocation/history/appeal is not implemented.
- Work is confined to `keeyx-gptx`. No `main`, Production OTP, OTP Staging, Railway Production, or Midtrans Production changes were made. Application version remains `1.0.0`.
## 2026-12-26 — PHASE401 online result authority and moderation audit

- Added `docs/phases/PHASE401_ONLINE_RESULT_AUTHORITY_ANTI_CHEAT_AND_MODERATION_AUDIT.md` and indexed it in `docs/phases/INDEX.md`.
- Source audit confirms queue roster canonicalization, validation of live formation/substitution actions, structured result validation against both stored squads, pairwise report agreement, and transactional/idempotent statistics/reward/All Rank settlement.
- **Release blocker:** `onlineMatchResult()` still derives the result from two client-submitted reports. The Android client currently sends a goals array, not a signed replay or authoritative event trace. Matching reports do not prevent two colluding clients from submitting the same fabricated score. The existing `simulateScheduledFixture()` is a separate automatic-fixture path and is not invoked to verify user-played reports.
- **Competitive-save gate remains fail-closed:** `validateCompetitiveSave()` passes `serverVerifiedRoster: false` unconditionally. This avoids trusting client digests but means competitive-save eligibility is not implemented until a trusted Xsave parser verifies roster identity and editor lineage.
- Chat report/block/remove/mute exists with operator review and audit; a full player ban/suspension/session-revocation/history/appeal workflow was not found. Chat mute is not an account suspension.
- No gameplay result, sanction, production data or client protocol was changed in this audit. Status **PARTIAL / RELEASE BLOCKER** pending a versioned server-authoritative result design, trusted competitive-save parsing and a proportionate, auditable sanction/appeal lifecycle.
## 2026-12-26 — Selective OTP Staging integration into keeyx-gptx

- Selectively integrated the post-baseline backend delta from `KeeyX-Resend-OTP-Staging` into `keeyx-gptx` at file level; no whole-branch merge was performed.
- Preserved the Gptx website, ID/EN variants, original navy/cyan theme, navigation, Telegram support, VIP preview, `YOUR FOOTBALL SAVE, YOUR CONTROL.`, and the added `Three Worlds, One Universe.` tagline.
- Midtrans notification validation uses the distinct server-side `MIDTRANS_SIGNATURE_SECRET_KEY` for SHA-512 and re-fetches transaction status from the Midtrans Core API before settlement.
- Enforced the annual `vip-365d` ceiling of **IDR 1,200,000** in the clean-install seed, migration 054 data correction, Admin catalog update API, public catalog response, shared checkout/Wallet plan lookup, and migration 055 PostgreSQL CHECK constraint.
- Added/registered migrations 049–055: All Rank covering/lexicographic indexes; cloud-save revision heads, backfill, legacy-writer synchronization and no-op guard; annual VIP price correction and database constraint.
- Admin console now supports email OTP request/verification, memory-only access-token handling, and owner-only TOTP setup/confirmation. Server-side allowlisting and role checks remain required.
- Imported the isolated PostgreSQL 16 capacity harness, loopback-only SMTP sink, extended OTP/cloud-save workload, route-aware capacity gates and 10/20 pool comparison workflow; re-fenced to `keeyx-gptx` and disposable test infrastructure only.
- Android OTP API client and test were already identical between Gptx and Staging and were not recopied. Gptx Native/PES, website and manual Release workflows were preserved.
- **Backend + PostgreSQL 16:** [run 51950526931](https://github.com/keeyx666/Native-Project/actions/runs/51950526931) **SUCCESS** on Gptx HEAD `6bea67b95e822c9594a01dac19b47ad58298eaec`; complete migration chain through 055 installed and annual-price constraint rejection tested.
- **Native unit tests:** [run 51950527004](https://github.com/keeyx666/Native-Project/actions/runs/51950527004) **SUCCESS** on the same HEAD, including repository audit, JVM tests, PESDB tooling, Debug APK compile, cloud `.Xsave`, backend syntax and All Rank contracts.
- **Capacity:** [run 51950368888](https://github.com/keeyx666/Native-Project/actions/runs/51950368888) **SUCCESS** at 1,000 synthetic VUs. With `PG_POOL_MAX=20`: live-sync p95 381.1 ms, mixed-backend p95 653 ms, cloud-save round-trip p95 2,451 ms, OTP full-flow p95 2,929.6 ms; 0 request failures and all capacity/integrity gates passed. With pool 10, OTP full-flow p95 was 3,449.4 ms, above the 3,000 ms threshold, so only pool 20 passed the full comparison. This is an isolated PostgreSQL 16 + localhost SMTP sink benchmark, not proof of live Railway/production capacity or real inbox delivery.
- `PG_POOL_MAX=20` is a benchmark recommendation only when PostgreSQL connection headroom supports it; the application default remains 10 and no production pool setting was changed.
- No Railway production deployment, Midtrans Production activation, real-money checkout, or physical-device verification was performed by this source integration.

## 2026-12-24 — X Universe portal, world separation, and player portrait binding
- Main KeeyX shell now has one visible **X Universe** button; opening it shows exactly X Legacy, X League and X Majesty.
- Redesigned world selector with separate identity accents and adaptive portrait/landscape cards. X League and X Majesty use independent headers without the main app dock; X Legacy retains the Master League shell.
- Removed direct Master League launch from the home quick-action grid; replaced it with Susunan XI so world entry is centralized.
- Player avatar helper now passes mapped PESDB card identity into PlayerPhotoView; real portrait retrieval works when a verified provider mapping/photo exists. Missing mappings still use fallback silhouette.
- Match 3D player is not yet production-real: active GLB remains procedural blockout; registry has no assigned individual model IDs. PES rig/weights/animation validation remains required.
- Build KeeyX #827 / run `51501782909`: **SUCCESS**; Native unit tests #2347 / run `51501782844`: **SUCCESS**.
- Release APK SHA-256: `8068f571df40e82dec1b097f4dafc65e36bad308fe4efe2e7efbbfeb8e003608`; diagnostics artifact `17733054437`.
- Work remains on `KeeyX-Update`; `main` unchanged. Physical-device visual verification remains outstanding.

## 2026-12-24 — Redesign UI utama KeeyX Native
- Menyatukan bahasa visual native dengan permukaan lebih tenang, kontrol utama solid, sudut komponen terukur, serta penanda vertikal warna klub pada heading panel.
- Merapikan header identitas KeeyX/klub, action rail, strip tab, dock navigasi, dan chrome Master League agar proporsional di potret maupun lanskap.
- Beranda kini memprioritaskan identitas klub dan empat metrik musim yang relevan: posisi, poin, laga dimainkan, dan selisih gol; grid menyesuaikan orientasi.
- Profil Klub memakai susunan lambang + identitas horizontal; layar awal tanpa save memakai app icon dan alur Buka save/Karier baru yang lebih jelas.
- Tombol Keluar di header Master League kini memakai konfirmasi keluar yang sama dengan header utama.
- UI pass code commit `bf7ea94e96cda1e569dc1e2a8628e164802c0710`; Build KeeyX #785 dan Native unit tests #2299 **SUCCESS** pada commit tersebut.
- CI awal menemukan import `ImageView` terlewat pada welcome screen; perbaikan masuk pada commit `bf7ea94e96cda1e569dc1e2a8628e164802c0710` lalu Release build, signature verification dan seluruh native tests berhasil.
- APK SHA-256: `a48c96ea30af015e5ba3e81e69655a82d5252ef4d903da99ebfa3de8419caf8f`; apksigner v2 verified; diagnostics artifact `17729719564`.
- Verifikasi tampilan pada perangkat Android fisik tetap diperlukan; belum diklaim selesai hanya berdasarkan CI.

## 2026-12-24 — Finalisasi sinkronisasi overlay musik pada index reference
- Panel utama native mengikuti alur `source-reference/index.html`: judul Now Playing → seekbar → transport controls → volume/mute → playlist; shortcut settings dan favorit tetap tersedia.
- Perbaiki crash tersembunyi pada refresh saat view artwork opsional tidak dibuat. Status judul, tombol playback, slider, lirik, dan daftar lagu kini tetap di-refresh.
- Seek asynchronous mempertahankan target posisi yang baru diminta sampai `MediaPlayer.onSeekComplete` mengonfirmasi posisi aktual. Posisi disimpan konsisten dan dibatasi durasi lagu; regression test ditambahkan.
- Panel mandiri dari tombol floating kini ikut menerima perubahan playback walaupun disc tidak attached; polling dikendalikan oleh lifecycle Activity/panel.
- Build KeeyX run `51490889145`: **SUCCESS** — signed Release APK, APK verification, R8 mapping, artifact upload. Artifact `17729072811`.
- APK Release 73,864,532 bytes; SHA-256 `d953d148e62dc2cc205e398a6b7af7c82758ccc02dec77e41ef5fa19c63ab334` cocok dengan `SHA256SUMS.txt`.
- Native unit tests run `51490889251`: **SUCCESS** — JVM tests, compile Debug APK, cloud `.Xsave` validation, backend syntax, dan All Rank leaderboard contract tests lulus.
- Verifikasi perangkat Android fisik masih diperlukan; sinkronisasi audio dari aplikasi/video eksternal tetap belum termasuk pada pekerjaan ini.

## 2026-12-24 — Penyelarasan UI overlay musik dan sinkronisasi playback
- Panel pemutar native disusun ulang mengikuti `source-reference/index.html`: header/Now Playing, seekbar, kontrol transport, volume/mute, dan playlist. Tampilan hero artwork besar serta strip tab atas tidak lagi memenuhi panel utama.
- Settings dan tombol favorit/playlist tersedia di header; fitur native lanjutan tetap tersedia melalui Settings dan kontrol playlist. Lirik hanya muncul saat pengguna mengaktifkannya dan tersedia.
- Perbaiki kontrol Play/Pause mini agar membaca status MediaPlayer aktual, bukan cache `ui_state`; sinkronisasi UI dipacu oleh listener playback service selama Activity aktif.
- Perbarui progress panel bubble setiap 250 ms saat panel terbuka. Artwork opsional tidak boleh menghentikan sinkronisasi judul, kontrol, seekbar, lirik, atau playlist ketika view thumbnail tidak ada.
- CI/Gradle untuk perubahan ini masih menunggu; verifikasi perangkat fisik tetap diperlukan. Sinkronisasi media dari aplikasi lain/video tetap belum diaktifkan karena membutuhkan izin Notification Listener eksplisit.

## 2026-12-24 — Perbaikan validasi roster karier baru (Alavés 0/30)
- Memperbaiki validasi yang sebelumnya mewajibkan setiap klub liga memiliki 30 pemain sumber, sehingga klub pilihan Barcelona ikut gagal hanya karena Deportivo Alavés tidak ditemukan pada save sumber.
- Mode roster resmi kini mewajibkan 30 pemain resmi untuk klub pilihan; klub lain memakai pemain sumber bila tersedia dan slot yang hilang dilengkapi roster KeeyX.
- Save dengan pemain sintetis ditandai sebagai mixed/generated; tidak dapat diklaim sebagai sumber roster PES resmi untuk karier berikutnya.
- Sumber resmi harus memiliki katalog `iml_world_v1.players` yang tidak kosong dan tidak bertanda generated. UI membedakan buka `.Xsave` resmi dari mulai dengan skuad fiktif KeeyX.
- Tes regresi mencakup lawan tanpa roster, klub pilihan kurang dari 30 pemain, provenance campuran, serta katalog sumber kosong/generated.
- Native #2260 dan Build KeeyX #758: **SUCCESS** pada commit `a85dcce07fab7125a9ccf486ad8e1d1ce07c11a1`.
- Release APK SHA-256: `da2c0cf70765072ad0c946090d732dd9e6e5a2cfe5ee476ef7ce1278f084371a`. Pemeriksaan perangkat fisik tetap diperlukan untuk memastikan alur pada UI Android.

## 2026-12-24 — Penyelarasan UI native, sesi akun Online, dan splash stadion sinematik
- Menyelaraskan lima kunci dock native dengan `index.html`: `home`, `players`, `money`, `coach`, dan `hist`; alias `money` diarahkan ke layar native `finance`.
- Mengarahkan shortcut modul lama ke halaman native yang sesuai dan menambahkan tes regresi alias navigasi.
- Mengganti splash native dengan foto stadion WebP yang sama dari referensi, zoom kamera perlahan, sorot lampu stadion, vignette, panel kaca wordmark, dan durasi 4,5 detik.
- Menampilkan status akun berdasarkan refresh token, menampilkan entitlement VIP yang benar-benar terverifikasi, dan memperbarui access token Online pada worker sebelum request.
- Memperbaiki filter musim Rank agar mengambil token segar; menambahkan tes asset WebP dan durasi splash.
- Native unit tests #2256 dan Build KeeyX #755: **SUCCESS** pada code checkpoint `215e5f992fa4b1c59a04b0bb56ad475217c47712`.
- Release APK SHA-256: `299c9c3a0928307d3b22bb197d83dc824f641dcd7b2e3fe4cc3113fd6049b179`. Pemeriksaan perangkat fisik tetap diperlukan untuk layout dan perilaku interaksi.

## 2026-12-22 — Audit statistik arsip melalui .Xsave
- Menambahkan tes integrasi ekspor dan impor ketat .Xsave untuk arsip musim yang berisi snapshot statistik pertandingan aktual.
- Memastikan snapshot tetap dapat divalidasi dan diagregasi menjadi statistik klub setelah round-trip, termasuk identitas klub dan nama historis.

## 2026-12-22 — Koreksi fixture uji pemulihan rollover
- Fixture kini secara eksplisit menyimpan marker dunia pada musim lama untuk merepresentasikan titik crash yang diuji.
- Tidak ada perubahan pada perilaku produksi; kegagalan CI sebelumnya berasal dari asumsi fixture terhadap marker yang belum dibuat.

## 2026-12-22 — Tes pemulihan rollover setelah penyimpanan database dunia
- Menambahkan skenario proses terhenti setelah umur pemain dunia dan kalender tersimpan, tetapi sebelum marker dunia diperbarui.
- Memastikan pemulihan menyelesaikan marker tanpa menaikkan umur pemain dunia untuk kedua kalinya.

## 2026-12-22 — Idempotensi pemanggilan ulang rollover
- State musim baru menyimpan penanda tujuan rollover.
- Pemanggilan ulang setelah transisi yang sama menjadi no-op, tanpa menaikkan umur atau membuat arsip ulang.
- Musim aktif yang belum selesai tanpa penanda transisi tetap ditolak.

## 2026-12-22 — Penguatan validasi rollover musim
- Rollover idempoten hanya bila nomor musim pada ringkasan dan state sama-sama menunjukkan musim tujuan; ketidaksinkronan kini ditolak.
- Validasi umur pemain dunia menolak nilai pecahan, tak hingga, negatif, dan di luar rentang integer sebelum mutasi.
- Tes integrasi mencakup pengulangan rollover, umur pecahan, dan identitas musim yang tidak sinkron.

## 2026-12-22 — Perbaikan fixture integrasi rollover
- Melengkapi tabel `squads` pada fixture agar lolos pemeriksaan SaveGuard dan dapat menguji transisi pada save yang memang dapat diedit.
- Menjaga validasi mode read-only produksi tetap ketat.

## 2026-12-22 — Diagnostik tes rollover
- Memperjelas pesan kegagalan pada tes integrasi rollover agar prasyarat save yang menolak transisi dapat diidentifikasi dari hasil CI.
- Tidak mengubah perilaku runtime aplikasi.

## 2026-12-22 — Uji integrasi rollover musim
- Menambahkan fixture karier minimal lengkap untuk menjalankan `rolloverCompletedSeason` end-to-end.
- Memverifikasi arsip musim lama, pembuatan jadwal/state musim baru, tanggal kalender, dan kenaikan umur pemain karier serta database dunia.
- Menambahkan skenario pemulihan ketika marker umur karier sudah maju tetapi umur database dunia belum diproses; retry harus melanjutkan tanpa menaikkan umur karier dua kali.
- Pengujian ini adalah integrasi JVM dengan repository/save fixture, bukan pengujian perangkat Android fisik.

- Memperbaiki import assertion pada tes regresi setelah CI mendeteksi kegagalan kompilasi tes; CI ulang diperlukan.
## 2026-12-22 — Uji pemulihan progres umur saat rollover terputus
- Menambahkan regresi untuk kondisi proses berhenti setelah marker umur pemain karier maju, tetapi marker database dunia belum maju.
- Memastikan retry tidak menaikkan umur karier dua kali dan tetap mengenali pekerjaan umur database dunia yang belum selesai.
- Menolak marker musim dunia yang berada di luar jendela pemulihan yang sah.
- Cakupan ini menguji aturan pemulihan marker; belum menggantikan uji integrasi rollover penuh pada repository.
- Perubahan hanya pada branch KeeyX-Update; menunggu CI.

## PHASE357 — Rekap performa klub dan perbandingan laga (21 Desember 2026)
- Statistik musim menampilkan rekap hasil klub dari snapshot statistik tim aktual yang valid.
- Mencakup menang/seri/kalah, gol memasukkan-kebobolan, rata-rata counter tersedia, dan penguasaan bola berbobot.
- Daftar per laga membandingkan kandang/tandang, lawan, skor, penguasaan, tembakan, tepat sasaran, operan sukses, dan tekel.
- Nilai tanpa sumber tetap —; statistik simulasi dan riwayat tanpa snapshot dikecualikan.

## PHASE357 — Tren performa individual per pertandingan (21 Desember 2026)
- Baris pemain pada rekap statistik musim kini membuka kronologi laga dari snapshot aktual yang valid.
- Detail menampilkan pekan, tanggal capture, kandang/tandang, lawan, skor, statistik laga, dan akumulasi gol/assist.
- Entri diberi label catatan pertandingan, bukan klaim penampilan resmi; data yang tidak tersedia tidak direkonstruksi.

## PHASE357 — Rekap performa pemain per musim (21 Desember 2026)
- Statistik musim menampilkan agregasi statistik individu dari snapshot pertandingan aktual yang valid.
- Rekap menggunakan stable player key dan menampilkan gol, assist, menit, tembakan, operan sukses, tekel, penyelamatan, serta cakupan catatan laga.
- Snapshot simulasi, rusak, dan riwayat tanpa data aktual tidak dicampur ke agregat.
- CI terbaru masih perlu dijalankan ulang untuk memverifikasi kompilasi dan unit test setelah perubahan ini.

## PHASE357 — Arsip statistik pertandingan dapat dibuka (21 Desember 2026)
- Jadwal menampilkan daftar laga dari musim aktif dan arsip musim yang memiliki snapshot statistik valid.
- Detail menampilkan skor, statistik tim/pemain, serta provenance; data yang hilang tetap —.
- Riwayat tanpa snapshot tidak direkonstruksi atau diisi angka buatan.
- CI #1255 menemukan dan memperbaiki pemanggilan render awal tab laporan yang tertinggal; hasil CI setelah seluruh perubahan masih menunggu.

## PHASE357 — UI laporan statistik pertandingan (21 Desember 2026)
- Laporan native dibagi menjadi Overview, Attack, Passing, Defense, dan Players.
- Mempertahankan rating pemain, gol/asist, dan statistik per tim dalam tab yang sesuai.
- Penguasaan bola dan akurasi operan yang tidak memiliki data dasar ditampilkan sebagai —, bukan angka rekaan.
- Implementasi UI belum dinyatakan lolos build sampai CI selesai.

## PHASE357 — Uji round-trip statistik .Xsave (21 Desember 2026)
- Menambahkan tes ekspor dan impor strict .Xsave untuk snapshot statistik pada meta.my_league_state_v1.played[round].match_stats_v1.
- Memastikan skor, statistik tim, menit pemain, dan provenance xG unavailable tetap terbaca setelah round-trip.
- Tes ini memvalidasi preservasi data codec, bukan integrasi online/cloud atau uji perangkat.

## PHASE357 — Perbaikan blocker kompilasi yang terungkap CI (21 Desember 2026)
- CI #1245 berhasil mencapai kompilasi Java tetapi menemukan error lambda pada pemilihan ulang foto pemain Home: variabel `card` bukan effectively final.
- Listener kini menangkap nilai pilihan melalui `selectedCard` final; perilaku fitur acak ulang tetap sama.
- Run #1245 gagal pada compile karena blocker tersebut; perubahan perbaikan menunggu workflow berikutnya. Tidak mengklaim build/test lulus.

## PHASE357 — Statistik aktual PlayMatch (21 Desember 2026)
- PlayMatch mengumpulkan counter pemain dengan identitas stabil yang dipisahkan berdasarkan ID tim, bukan slot lapangan.
- Statistik pemain yang keluar saat pergantian tetap melekat pada pemain tersebut; pemain pengganti memulai counter terpisah.
- Snapshot aktual menyimpan possession ticks, shots, shots on target, passes, completed passes, tackles, saves, corners, goals, dan minutes played yang tersedia.
- GameScreens meneruskan snapshot ke MatchDay agar tersimpan bersama hasil pekan; xG tetap unavailable pada jalur live.
- Menambahkan tes pemisahan statistik dan menit bermain lintas pergantian pemain. CI terbaru masih perlu diverifikasi.

## PHASE357 — Integrasi snapshot ke MatchDay (21 Desember 2026)
- `MatchDay.playNextRound` kini menyimpan `match_stats_v1` bersama hasil pekan dalam satu commit meta.
- Snapshot mencatat skor, event gol/assist ber-ID pemain stabil, dan xG model hanya pada simulasi MatchEngine.
- Jalur hasil pertandingan live menyimpan event gol/assist sebagai aktual, tetapi xG unavailable; possession/tembakan/operan/tekel/penyelamatan/menit/rating belum diklaim tersedia.
- Menambahkan `MatchDayStatisticsSnapshotTest` untuk provenance, stable player ID, dan identitas pertandingan.
- Workflow unit test dari commit integrasi sebelumnya dibatalkan oleh antrean push; hasil CI commit terbaru belum diverifikasi. Belum ada klaim build/test lulus.

## PHASE357 — Model snapshot statistik v1 (21 Desember 2026)
- Menambahkan `MatchStatsSnapshot` sebagai serializer/parser murni Java dengan schema version 1, match ID, mode, engine model, ID tim, timestamp, skor, statistik tim/pemain, dan provenance.
- Validasi stable player key `teamId:stablePlayerId`, timestamp wajib, skor dan ID tim, serta batas 64 KiB per snapshot. Nilai null tidak disamakan dengan nol.
- Menambahkan `MatchStatsSnapshotTest` untuk null-vs-zero, slot ID ditolak, schema tak dikenal, skor/ID tim invalid, dan batas ukuran.
- Belum integrasi ke MatchDay/PlayMatch dan belum ada migrasi atau perubahan UI. Unit test/CI belum dijalankan atau diverifikasi.

## PHASE357 — Audit tes & rancangan persistensi (21 Desember 2026)
- Audit tes yang ada: MatchDayResultIntegrityTest, PlayMatchTest, LiveMatchSimTest, MatchEngineTest mencakup validasi fixture, hasil, determinisme, dan simulasi; belum ada test khusus snapshot MatchStats atau round-trip snapshot melalui .Xsave.
- Rancangan dipilih: simpan snapshot berversi di dalam entri fixture yang sudah ada, `my_league_state_v1.played[round].match_stats_v1`, agar satu commit meta memuat hasil dan snapshot bersama.
- Identitas pemain snapshot harus berupa stable ID, bukan indeks slot. Null/unavailable dibedakan dari angka nol.
- Statistik skip MatchEngine hanya skor/gol dan estimasi model xG yang tersedia; LiveMatchSim tidak dianggap sumber counter faktual; PlayMatch dapat menyimpan counter gameplay setelah pemetaan ID/menit/validasi.
- Online League/All Rank tetap server-authoritative; snapshot klien tidak boleh menentukan ranking atau reward.
- Detail: bagian 11 PHASE357.
- **Status:** rancangan persistensi terdokumentasi; belum ada kode produksi/test baru, build, atau CI yang dijalankan. `main` tidak diubah.

## Audit jalur statistik pertandingan — PHASE357 (21 Desember 2026)
- Audit Skip/Simulasi: `MatchDay.playNextRound` menyimpan skor, gol/assist terbatas, dan statistik pemain CPU terbatas; belum ditemukan snapshot lengkap `MatchStats`.
- Audit Tonton: `LiveMatchSim` memerankan skor/gol dari `MatchEngine.Result`; counter operan/tekel/tembakan/penyelamatan/possession/corner adalah hasil simulasi visual, bukan event aktual dari mesin penentu skor. Jangan simpan atau labeli sebagai statistik faktual.
- Audit Main sendiri: `PlayMatch` memiliki counter event gameplay dalam memori, tetapi `saveLive` belum menyimpan snapshot tersebut. `toResult()` mengisi xG 0/0, sehingga xG harus dianggap unavailable, bukan nol aktual.
- Jalur quit membuang statistik parsial dan menyelesaikan fixture melalui simulasi `MatchEngine`; kebijakan ini perlu eksplisit sebelum diubah.
- Temuan tambahan: possession default 50% dan akurasi operan default 0% ketika denominator nol berisiko menyamarkan data tidak tersedia; MOTM saat ini menilai seluruh 22 slot; rating merupakan formula heuristik.
- Detail dicatat di `docs/PHASE357_MATCH_STATISTICS_V1_SPEC.md`, bagian 10.
- **Status:** audit source selesai untuk jalur ini; tidak ada implementasi kode. Build/test/device belum dijalankan. `main` tidak diubah.

## PHASE357 — KeeyX Match Statistics v1 (21 Desember 2026)
- Menetapkan lima tab laporan pertandingan: Overview, Attack, Passing, Defense, dan Players.
- Menentukan katalog statistik tim, passing, defense, goalkeeper, pemain, serta visual analisis dengan syarat data aktual tersedia.
- Menetapkan provenance ACTUAL / DERIVED / UNAVAILABLE; nilai yang tidak tersedia tidak boleh diganti nol atau angka perkiraan.
- Menetapkan kebutuhan snapshot statistik pertandingan berversi, terhubung ke match ID, ditulis secara atomik, dan dipisahkan antara Offline .Xsave, Online League, dan All Rank.
- Audit baseline: MatchStats sudah menghitung sejumlah metrik dalam memori, tetapi snapshot lengkap yang persisten pada ledger pertandingan belum terverifikasi. Riwayat lama tanpa snapshot harus menampilkan “Statistik tidak tersedia”.
- Dokumen spesifikasi: `docs/PHASE357_MATCH_STATISTICS_V1_SPEC.md`.
- **Status:** spesifikasi produk/UI dicatat; implementasi, build, unit test, dan uji perangkat belum dilakukan atau diverifikasi pada tahap ini. `main` tidak diubah.

## Penyempurnaan kartu pertandingan X LEGACY (21 Desember 2026)
- Kartu pertandingan berikutnya kini menampilkan tanggal fixture jika tersedia di data musim, bersama nama liga dan pekan.
- Kartu hasil terakhir menggunakan baris hasil yang sama dengan panel hasil liga: lawan, status kandang/tandang, pekan, dan skor relatif terhadap klub pengguna.
- Latar kartu pertandingan dibuat solid; gradien dekoratif dihapus agar konsisten dengan arah visual dashboard yang lebih tenang.
- Tidak menambahkan tanggal/jam rekaan; jika tanggal tidak tersedia, metadata hanya menampilkan liga dan pekan.
- Build, unit test, dan uji perangkat belum diverifikasi pada commit ini.

## Penyederhanaan dashboard X LEGACY (21 Desember 2026)
- Panel ringkasan musim memakai latar solid dan garis aksen yang lebih halus; menghapus glow/gradien radial agar informasi klub, liga, peringkat, poin, dan statistik lebih mudah dibaca.
- Mempertahankan data dan susunan fitur yang sudah ada: hero pemain acak, pertandingan berikutnya, hasil terakhir, ringkasan musim, ganti klub, tindakan cepat, dan catatan save.
- Tidak mengubah alur penyimpanan atau data karier.
- Build, unit test, dan uji perangkat belum diverifikasi pada commit ini.

## Dashboard X LEGACY — Hero pemain acak (21 Desember 2026)
- Hero pemain tetap dipilih acak dari katalog pemain yang tersedia dan disimpan agar stabil saat dashboard dibuka ulang.
- Menambahkan tombol kecil Acak ulang untuk mengganti pemain hero secara manual; jika tersedia lebih dari satu pemain, pilihan baru tidak mengulang pemain yang sedang tampil.
- Foto, nama, posisi, dan OVR tetap diambil dari data pemain terpilih, bukan data contoh.
- Perubahan hanya pada dashboard X LEGACY; mode X LEAGUE dan X MAJESTY tidak disentuh.
- Build, unit test, dan uji perangkat belum diverifikasi pada commit ini.

## Implementasi awal Mode Selector native (21 Desember 2026)
- Menambahkan `NativeModeSelector.java` sebagai layar awal tiga dunia: X LEGACY, X LEAGUE, dan X MAJESTY.
- Menampilkan batas data setiap mode; X LEGACY diarahkan ke karier offline, X LEAGUE dan X MAJESTY memiliki route layar terpisah sebagai kerangka UI.
- Logo KeeyX/header kembali ke pemilih dunia; tombol Back dari root mode kembali ke pemilih tanpa menghapus data.
- Startup diarahkan ke pemilih dunia. Layout kartu disiapkan untuk portrait dan landscape.
- Belum mengaktifkan integrasi server Liga/All Rank, belum menyelesaikan dashboard, dan belum memverifikasi build/tes/perangkat.

## Implementasi UI native — Klub > Game / Skuad (21 Desember 2026)
- Mengembangkan layar `GameScreens.squad()` agar daftar pemain terpisah menjadi SUBSTITUTES dan RESERVES berdasarkan slot 11–22 dan pemain di luar slot.
- Menambahkan pengurutan daftar Game: Slot, OVR, Posisi, Nama, Usia, dan Lelah, termasuk arah urutan.
- Mode Slot mempertahankan urutan slot cadangan 11–22 dan menampilkan slot kosong pada posisi yang benar. Slot kosong dapat diisi pemain yang sedang dipilih melalui repository native.
- Menambahkan panel aksi Edit/Batal untuk pemain terpilih; interaksi lapangan untuk tukar pemain dan menetapkan kapten tetap dipertahankan.
- Menggunakan data native yang sudah ada untuk status cedera/siap, form A–E, OVR, dan kelelahan; tidak menambah data simulasi.
- Perubahan kode:
  - `GameScreens.java` commit `31605812be86fdc2785e88c7f64f0607b64cfce7`
  - perbaikan import `Comparator` commit `7a08f22e0096f92488b1fcbe365dff110fdcd4b5`
  - perbaikan urutan slot cadangan commit `0e53ef25439057d9f1e99c7d9965eb78876bef2b`
- **Verifikasi**: workflow GitHub Actions untuk build #420 masih `queued`; Native unit tests #1169 masih `pending` saat dicatat. Belum boleh dinyatakan build maupun tes berhasil. Pemeriksaan perangkat potret/lanskap juga belum dilakukan.
- Catatan: ini implementasi awal UI; perlu review hasil build dan tes sebelum lanjut menganggap tahap Game selesai.

## Audit UI lanjutan — Klub > Game / vGame (21 Desember 2026)
- Referensi yang dibandingkan: `source-reference/index.html` fungsi `vGame()` dan native `GameScreens.squad()` pada branch `KeeyX-Update`.
- **Sudah ada di native**: lapangan 11 pemain, slot kosong, foto/avatar, posisi, rating, kapten, penanda cedera, interaksi pilih/tukar pemain, tahan slot untuk kapten, daftar pemain non-starter, indikator status Cedera/Siap, form A–E dari `iml_form_v1`, indikator Lelah dari `repo.fatigue()`, dan layout dua kolom saat lanskap.
- **Selisih UI/UX yang terverifikasi terhadap vGame**:
  1. Native belum menyediakan bilah urut khusus Game (slot, posisi, nama, usia, CA, PA, form, lelah) beserta tombol arah naik/turun.
  2. Daftar native menggabungkan seluruh pemain non-starter ke satu panel CADANGAN; referensi memisahkan SUBSTITUTES (slot 11–22, termasuk slot kosong) dan RESERVES.
  3. Native belum menampilkan kapasitas substitusi sebagai hitungan x/12 dan baris slot cadangan kosong sesuai urutan slot; urutan saat ini hanya berdasarkan OVR.
  4. Referensi menyediakan pemilihan pemain pada daftar dengan bilah aksi Edit/Batal; native saat ini hanya menyorot pemain dari ketukan baris dan memakai interaksi lapangan untuk pertukaran.
  5. Referensi menampilkan Status dan Lelah sebagai kolom tabel yang konsisten; native menaruh grade dan lelah sebagai metrik kecil di sisi kartu. Perlu perapian agar mudah dibaca di potret dan lanskap.
- **Batas data**: jangan mengarang status form atau kelelahan jika metadata tidak tersedia. Grade `iml_form_v1` yang tidak ada saat ini ditampilkan sebagai “-”; pertahankan perilaku aman ini.
- **Rencana UI berikutnya**: tambahkan state urut/arah khusus Game, pisahkan Substitutes dan Reserves berdasarkan slot 11–22 vs pemain di luar daftar slot, tampilkan slot substitusi kosong, dan tambahkan mode pilih/Edit/Batal dengan tetap memakai repository native yang ada. Pertahankan aksi tukar dan pengaturan kapten. Setelah itu audit responsif potret/lanskap.
- **Status**: audit source selesai untuk perbandingan ini; belum ada perubahan kode UI dan belum ada build atau tes perangkat. Checkpoint 18 Desember menyebut status/lelah belum ada, tetapi pemeriksaan source terkini menunjukkan keduanya sudah ada; catatan ini memperbarui checkpoint tersebut.

## Revisi keputusan — Ganti Klub Online tanpa pertukaran skuad (21 Desember 2026)
- Keputusan terbaru pengguna **membatalkan** desain Career Offers Online dan pertukaran skuad dua arah yang dicatat sebelumnya. Jangan implementasikan tawaran klub antarpengguna, persetujuan manajer klub tujuan, atau pertukaran roster untuk fitur ini.
- Online League tetap sepenuhnya dikelola pengguna sungguhan; tidak ada klub CPU yang mengambil alih atau menjadi pihak dalam perpindahan.
- Fitur yang diinginkan adalah **Ganti Klub** sederhana ketika pengguna bosan: roster/skuad dan pemain milik pengguna tetap sama; tidak ada pemain yang dipindahkan, ditukar, dihapus, atau diganti. Yang berubah hanya identitas visual klub berupa logo/lambang klub yang dipilih.
- Perubahan hanya boleh dilakukan pada akhir musim atau awal musim, sebelum kompetisi musim baru berjalan. Tidak boleh dilakukan di tengah musim.
- Validasi dan simpan perubahan secara atomik di server agar identitas klub yang ditampilkan konsisten di profil, halaman klub, dan kompetisi. Jangan mengubah kepemilikan pemain, statistik, kontrak, usia, atribut, atau riwayat pemain.
- Spesifikasi ini menggantikan seluruh catatan sebelumnya tentang Career Offers Online, persetujuan manajer klub tujuan, membawa skuad, dan pertukaran skuad. Catatan Career Offers Offline tetap terpisah dan tidak berubah.
- Status: keputusan desain dicatat; implementasi belum diverifikasi dan tidak ada kode aplikasi yang diubah pada catatan ini.

## Keputusan gameplay — pertukaran skuad dua arah pada Career Offers Online (21 Desember 2026)
- Klarifikasi pengguna: ketika manajer pindah dari klub lama ke klub tujuan, **skuad klub tujuan juga berpindah ke klub lama pengguna**. Mekanismenya adalah pertukaran skuad penuh dua arah, bukan sekadar membawa skuad lama ke klub baru.
- Skuad klub lama pengguna berpindah dan didaftarkan ke klub tujuan; seluruh skuad klub tujuan berpindah dan didaftarkan ke klub lama pengguna.
- Kedua skuad harus tetap utuh. Pertahankan identitas pemain, usia, atribut, kontrak, statistik, dan riwayat karier; tidak boleh ada pemain hilang, terduplikasi, atau terdaftar pada dua klub sekaligus.
- Keuangan, anggaran, fasilitas, reputasi, dan identitas masing-masing klub tetap melekat pada klubnya. Kontrak pemain tetap melekat pada pemain; kewajiban gaji mengikuti klub tempat pemain terdaftar setelah pertukaran. Server wajib memvalidasi batas gaji dan kelayakan registrasi sebelum transaksi.
- Pertukaran hanya boleh berlangsung pada transisi antarmusim melalui transaksi server yang atomik. Validasi kapasitas skuad, registrasi, kontrak, anggaran gaji, kepemilikan pemain, divisi, dan aturan kompetisi. Jika salah satu sisi tidak memenuhi syarat, batalkan seluruh pertukaran dan tampilkan alasannya; jangan melakukan pertukaran parsial atau menghapus pemain.
- Keputusan ini memperjelas dan melengkapi spesifikasi Career Offers Online sebelumnya. **Belum diimplementasikan atau diverifikasi di kode**; ini adalah aturan desain untuk audit dan implementasi berikutnya. Tidak ada kode aplikasi yang diubah pada catatan ini.

## Keputusan gameplay — Career Offers Online dengan skuad lama (21 Desember 2026)
- Pengguna menyetujui Career Offers untuk Online League pada akhir musim. Manajer dapat menerima tawaran klub lain atau bertahan.
- Jika tawaran diterima, manajer boleh membawa skuad klub lamanya ke klub baru. Pertahankan identitas pemain, usia, kemampuan, kontrak, statistik, dan riwayat karier yang sah.
- Perpindahan hanya diproses server pada transisi antarmusim; dilarang saat musim berjalan. Tidak boleh ada duplikasi pemain, kepemilikan ganda, atau roster yang tidak konsisten.
- Klub tujuan menggunakan anggaran dan fasilitas klub tujuan; saldo/keuntungan klub lama tidak ikut terbawa.
- Server memvalidasi kapasitas skuad, registrasi pemain, kontrak, divisi, dan kelayakan kompetisi sebelum mengesahkan perpindahan. Jika roster klub tujuan perlu dikosongkan/diatur ulang, lakukan dengan aturan transfer dan registrasi yang eksplisit; jangan menghapus data pemain atau riwayat.
- Tawaran dan penempatan klub ditentukan sistem berdasarkan reputasi/performa manajer, kebutuhan klub, divisi, serta kapasitas kompetisi. Tampilkan ringkasan tawaran dan pilihan Terima/Tolak/Bertahan.
- Aturan ini menggantikan ketentuan roster Online sebelumnya yang menyatakan skuad resmi tidak dapat diganti sepanjang musim: perubahan tetap terkunci selama musim, tetapi skuad dapat berpindah secara utuh saat jeda antarmusim setelah validasi server.
- Belum diklaim terimplementasi; ini keputusan desain untuk audit dan implementasi berikutnya. Tidak ada kode aplikasi yang diubah pada catatan ini.

## Keputusan gameplay — perpindahan klub akhir musim (21 Desember 2026)
- Pengguna menyetujui rekomendasi sistem **Career Offers**: pada akhir setiap musim Offline, tampilkan tawaran dari beberapa klub yang memenuhi syarat; pemain dapat menerima satu tawaran atau memilih bertahan.
- Fitur **Ganti Klub** manual tetap tersedia untuk karier Offline. Perpindahan hanya boleh sebelum pertandingan pertama musim berjalan atau setelah musim selesai; jangan izinkan perpindahan di tengah musim.
- Seluruh alur perpindahan klub, tawaran, pergantian skuad, jadwal, klasemen, keuangan, dan identitas karier harus dibatasi ke save Offline. Jangan sediakan perpindahan klub untuk Online League.
- Saat menerima tawaran, tampilkan ringkasan klub tujuan (nama, liga/kompetisi, reputasi/kekuatan bila datanya tersedia, anggaran, dan kondisi skuad) serta konfirmasi. Sediakan pilihan “Terima tawaran” dan “Bertahan”.
- Buat backup sebelum mutasi save; perpindahan harus transaksional dan menjaga konsistensi roster, jadwal, hasil musim, kompetisi, dan format Xsave.
- Audit menemukan NativeClubSwitchService dan tombol Ganti klub sudah ada di CareerScreens; implementasi tawaran akhir musim otomatis belum diverifikasi. Ini adalah pekerjaan lanjutan, bukan klaim sudah selesai.
- Tidak ada kode aplikasi yang diubah pada catatan keputusan ini.

## Keputusan produk — editor JSON mentah ditiadakan (21 Desember 2026)
- Keputusan pengguna: fitur editor JSON mentah tidak diperlukan dan dikeluarkan dari ruang lingkup KeeyX, termasuk versi VIP Offline. Jangan membuat UI, tombol, menu, atau API untuk mengedit save sebagai JSON mentah.
- Audit source native `CareerScreens.java` dan `GameScreens.java` tidak menemukan UI editor JSON mentah; jadi tidak ada komponen editor native yang perlu dihapus pada branch ini.
- Catatan penting: jangan menghapus fungsi/dukungan serialisasi JSON seperti `JSON.rawJSON` yang dipakai legacy untuk menjaga presisi angka besar. Itu bagian kompatibilitas data, bukan fitur editor JSON mentah.
- Perbarui daftar parity dan rencana migrasi: editor JSON mentah = **DIBATALKAN / OUT OF SCOPE**, bukan gap implementasi.
- Fitur save lain tetap dipertahankan: backup, restore, impor/ekspor .Xsave, salin liga dari backup (masih perlu audit/implementasi), dan pembersihan arsip.
- Tidak ada kode aplikasi yang diubah; hanya keputusan scope yang dicatat.

## Audit lanjutan — backup, restore, arsip, dan editor JSON (21 Desember 2026)
- `CareerScreens` memiliki cadangan privat di `filesDir/backups`: gzip, penulisan temp-file + sync + rename atomik, dan retensi maksimal 3 file. Setiap backup juga menulis slot `AUTO` melalui `KxMlEntry.writeSlot`.
- Restore memilih backup valid terbaru; jika file terbaru rusak, kandidat berikutnya dicoba. Pengguna mengonfirmasi sebelum dokumen aktif diganti. Restore memuat dokumen ke sesi aktif dan menandainya dirty; perubahan belum diekspor ke file sampai ekspor dilakukan.
- Pembersihan riwayat sudah ada di layar Sejarah & Trofi. UI membuat backup lebih dulu; repository membersihkan history generik, detail proses simulasi lama, dan rating per laga lebih dari dua musim terakhir. Kode menyatakan trofi, hasil musim, skuad, pemain, kontrak, dan keuangan tidak disentuh.
- `SaveFileCodec` sudah punya validasi tabel/kolom/baris, batas ukuran, envelope `keeyx-career-save`, gzip, ekspor ke .Xsave, serta penolakan format legacy yang sekadar diganti ekstensi oleh `readXsave`. Tes `SaveFileCodecTest` mencakup round-trip, metadata envelope, password lama, data rusak, dan renamed legacy. Autosave internal terpisah memakai Android Keystore + AES-GCM dan gzip.
- `NativeSaveRepository` yang diperiksa hanya menyediakan baca/edit pemain, parameter, overall, nomor punggung, skuad, dan dirty marker; bukan API untuk salin satu liga dari backup.
- **Gap penting**:
  1. Backup manual di layar ini menyimpan maksimal 3 backup, dan restore UI otomatis memilih backup valid terbaru; belum ditemukan daftar pemilihan backup historis atau tombol ekspor/berbagi backup terpisah.
  2. Klaim UI “dicadangkan otomatis di memori aplikasi” tidak sepenuhnya menggambarkan persistensi: backup file memang ditulis, tetapi harus dites saat storage penuh, crash, dan rename gagal. Backup sebelum bersih juga bisa gagal jika penulisan slot AUTO gagal.
  3. Belum ditemukan implementasi native UI/API untuk “salin liga dari backup” dalam file yang diaudit.
  4. Belum ditemukan editor JSON mentah di UI native `CareerScreens` / `GameScreens`. Jangan menambahkannya tanpa parser aman, allowlist field, validasi schema, backup wajib, dan pembatas Offline/VIP.
  5. `cleanArchive()` menandai integritas saat mengubah rating/proses/history; perlu tes regresi agar tidak menghapus history yang masih dibutuhkan statistik/rekap.
  6. Backup restore menggunakan `readXsave` strict; perlu verifikasi kompatibilitas dengan semua varian .Xsave resmi yang pernah dirilis, terutama file terenkripsi lama yang saat ini ditolak oleh strict reader.
- **Kesimpulan tahap ini**: backup/restore dasar, pembersihan arsip, dan codec .Xsave native memang ada. Salin liga dari backup dan editor JSON mentah belum terverifikasi/tertemukan. Parity keseluruhan tetap parsial.
- Tidak ada kode aplikasi yang diubah; catatan audit saja. Tes yang disebut tersedia di source, tidak dijalankan pada audit ini.

## Audit lanjutan — fitur VIP Offline dari legacy index (21 Desember 2026)
- Audit source branch `KeeyX-Update` (bukan hanya nama kelas):
  - **Sudah ada logika native** di `NativeCareerRepository`: `healAll()`, `boostAll()`, `caPaAll()`, `contractAll()`, `ageAll()`; sinkronisasi record dunia untuk CA/PA dan kontrak; serta data kesehatan `iml_health_v1`.
  - **Sudah ada UI VIP** di `CareerScreens` dan `GameScreens`: tombol Pulihkan semua, Naikkan kemampuan semua, Set CA/PA semua, Perpanjang semua kontrak, Ubah umur semua. Handler UI memanggil `VipStatus.require(ADVANCED_PLAYER_EDITOR)`; edit dana/saldo memakai `ADVANCED_CLUB_EDITOR`.
  - **Mode editor kompetitif ditolak** oleh `PlayerEditorAccessPolicy`; `NativePlayerEditorRepository(document, mode)` wajib menerima mode dan menolak `COMPETITIVE`. Tes `competitiveModeRejectsEditorBeforeAnyMutation` dan `offlineEditMarksSaveIneligibleForCompetitiveValidation` tersedia.
  - **PESDB sudah punya alur native**: impor profil pemain dan sinkron roster karier baru melalui `CareerScreens`, `PesdbFetcher`, `KxPesdbSync`; ada `KxPesdbSyncTest`. Ini bukan bukti seluruh fitur impor legacy sudah setara.
  - **Latihan individu punya mesin native**: `KxTraining.applyWeek()` menambah poin perkembangan dan menulis kenaikan atribut ke `iml_growth_v1`; nilai hari `high` juga sudah dipetakan sebagai beban intens.
- **Tes repository yang ditemukan**: `NativeCareerRepositoryTest.bulkActionsFollowLegacyRules` mencakup heal, boost, CA/PA, dan kontrak; `NativePlayerEditorRepositoryTest` mencakup edit pemain, validasi batch, round-trip Xsave, dan penolakan mode kompetitif. Tes tersedia di source, tetapi belum dijalankan dalam audit ini.
- **Gap/risiko yang masih terbuka**:
  1. Fitur tambah pemain, hapus pemain, dan hapus duplikat secara aman belum ditemukan sebagai API native yang terverifikasi. Checkpoint sebelumnya juga mencatat tombol "+ Tambah" dan "Hapus ganda" belum ada.
  2. Gate VIP berada pada handler UI; repository aksi massal tidak semuanya mengunci entitlement VIP secara mandiri. Perlu audit jalur pemanggil agar tidak ada entry point alternatif yang melewati gate.
  3. `NativeCareerRepository` tidak menerima parameter mode Offline/Competitive. UI membatasi akses dan player-editor repository punya policy terpisah, tetapi aksi massal karier harus diberi perlindungan mode yang eksplisit/terpusat sebelum dianggap aman.
  4. `healAll()` memodifikasi objek meta sebelum `commitMeta()` menjalankan `guardWrite()`; perlu cek agar save read-only tidak mengalami mutasi objek cache sebelum penolakan.
  5. Impor PESDB profil pemain bukan sama dengan sinkronisasi seluruh roster; cakupan data, validasi identitas provider, dan kompatibilitas harus diperiksa terpisah.
  6. Backup/restore, salin liga dari backup, pembersihan arsip, dan editor JSON mentah belum terverifikasi dalam audit bagian ini.
- **Kesimpulan tahap ini**: aksi massal inti dan beberapa gate/UI sudah ada, bukan perlu dibuat ulang. Status keseluruhan VIP Offline tetap **parsial — belum lulus parity audit** sampai gap di atas diperiksa dan dites.
- Tidak ada source aplikasi yang diubah; audit ini hanya menambahkan catatan dokumentasi.

## Fitur VIP Offline — dipertahankan dari legacy index (21 Desember 2026)
- Keputusan produk: fitur editor/admin yang ditemukan pada `source-reference/index.html` tetap dimasukkan ke KeeyX sebagai **VIP khusus mode Offline**; jangan dianggap fitur Online League.
- Cakupan yang wajib diaudit dan dipertahankan saat migrasi native:
  - Edit massal CA/PA pemain.
  - Pulihkan/heal seluruh pemain.
  - Perpanjang kontrak pemain secara massal.
  - Ubah usia pemain.
  - Tambah dan hapus pemain.
  - Deteksi dan hapus kartu/pemain duplikat dengan pembersihan referensi terkait (squad dan metadata).
  - Edit posisi pemain.
  - Import/sinkronisasi data PESDB.
  - Salin/pulihkan data liga dari backup.
  - Bersihkan riwayat/arsip data.
  - Editor JSON mentah untuk save.
- Batas keamanan data: semua aksi tersebut hanya boleh berjalan pada save Offline yang dipilih pengguna. Aksi tidak boleh mengubah roster, atribut, kontrak, usia, atau data kompetitif Online League, termasuk melalui import, backup/restore, atau editor mentah.
- Integritas save: gunakan format `.Xsave` sebagai format karier yang didukung; jangan menganggap mengganti ekstensi file `.imlsave` menjadi `.Xsave` sudah membuatnya kompatibel. Validasi struktur, versi, dan integritas sebelum import/restore.
- Implementasi UI wajib native Android Java; tidak membawa UI WebView/HTML/JavaScript dari index. Pertahankan perilaku/fungsi, desain ulang antarmuka secara native.
- Status saat dicatat: **keputusan dan cakupan sudah disetujui; implementasi/paritas tiap aksi belum diverifikasi satu per satu.** Untuk setiap aksi, audit UI, gate VIP, pembatas Offline, repository/persistensi, validasi data, dan tes. Jangan tandai selesai hanya karena tombol atau nama kelas tersedia.
- Catatan pemisahan: alat administrasi/editor legacy bukan fitur gameplay Online. Jangan tampilkan atau aktifkan pada Online League.
- Belum ada perubahan kode aplikasi pada catatan ini.

## Audit performa — kaset dan cache logo klub
- `KxCassetteView` menggunakan `Path` dan batas `RectF` yang dipakai ulang; tidak lagi mengalokasikan objek-objek gambar tersebut pada setiap frame. Garis reel memakai rotasi Canvas dengan titik unit tetap, bukan menghitung sin/cos tiap spoke pada setiap frame.
- `NowPlayingPanel` memberi tahu `MusicNow` bahwa panel lirik terlihat, sehingga metadata dan lirik tetap muncul saat panel kaset aktif. Pembaruan teks status hanya dilakukan bila nilainya berubah.
- `ClubCrests.fetch()` kini memeriksa cache memori, menyimpan hasil decode ke LruCache, menggabungkan callback untuk permintaan klub yang sama, dan mengingat logo yang tidak ditemukan agar tidak mengulang request jaringan terus-menerus. Pergantian slug menghapus kedua variasi kunci cache.
- Status: source di branch main diperbarui; belum dikompilasi Gradle atau diverifikasi di perangkat.

## Audit performa — pemuatan musik sesuai kebutuhan
- MusicNow kini memisahkan pemuatan metadata/sampul dari permintaan lirik. Metadata dan sampul hanya diproses saat musik sedang berjalan atau panel musik terlihat; lirik hanya diminta saat panel musik terbuka.
- Saat aplikasi dibuka dengan musik berhenti dan panel tertutup, tidak ada ekstraksi metadata, decode sampul, atau permintaan LRCLIB yang otomatis berjalan.
- Status: source di branch main diperbarui; menunggu kompilasi Gradle, unit test, dan uji perangkat.

## Audit audio — volume stabil saat pergantian lagu
- Menghapus fade-out 2,5 detik yang masih menurunkan gain menjelang akhir setiap lagu. Gain sebelumnya kembali ke 100% saat lagu berikutnya mulai, sehingga perubahan itu dapat terdengar seperti volume mendadak naik.
- Tidak ada fade-in maupun fade-out otomatis; volume keluaran hanya mengikuti slider, mute, dan ducking Audio Focus. Jeda 2 detik antar-lagu tetap dipertahankan.
- Status: source di branch main diperbarui; menunggu build Gradle dan uji perangkat (speaker, headset, Bluetooth).

# KeeyX Change Log

## Tahap 19 (belum dikompilasi Gradle/diuji perangkat)
- Klub > Pemain: daftar kartu gaya index (foto, posisi/umur/negara, statistik, nomor + kaki, Detail CA/PA/Skill), cari, urut + arah, kelompok Starters/Substitutes/Reserves.

## Tahap 17 (belum dikompilasi Gradle/diuji perangkat)
- Transfer: detail pemain satu halaman tiga panel (`KxMlTransferDetail`, `ScoutText`); laporan scout lama dihapus.
- Eropa: pencetak gol klub sendiri per laga (Matchday dan leg babak gugur); `GoalSummary` + `GoalSummaryTest`.
- Eropa: tampilan Bagan babak gugur (kolom per babak) di samping Kartu; `KoBracket` + `KoBracketTest`.
- Papan statistik: baris dengan logo klub, foto pemain, bilah warna dan nilai (Top skor, Assist, Rating). Logika bilah di `StatBars` + `StatBarsTest`.

## Tahap 16 (belum dikompilasi/diuji perangkat)
- Skuad: pengalih Skuad | Kedalaman dan bagan kedalaman per posisi.
- Beranda: tab Kotak masuk (tugas diturunkan dari kondisi save).
- Rencana mingguan: preset latihan + Pulihkan yang terakhir; alias hari "high" (nilai asli save) untuk intens.
- Eropa: zona tabel fase liga dan pemilih matchday.
- Perbaikan: hapus kode tak terjangkau setelah return di KxMasterLeague.squad().

## Phase 14 — Auto-play setting
- Added persistent background soundtrack auto-play toggle in Pengaturan > Umum.
- Toggle state is saved and applied immediately; off stops playback, on enables playback when app is opened.
- Music panel and user playlist remain separate.

## Phase 17 – 3D Match Preview (prototype)
- Added an OpenGL ES 2.0 match preview launched from the Master League match panel.
- Renders a pitch, field markings, 22 stylized player models and an animated ball.
- This is an initial visual prototype; full realistic character meshes, motion capture-style animations, match controls, AI and integration with match results remain future work.

- Phase 21: bind tattoo visibility to explicit player profile flags in scout and detail views.

## Phase 32 – Player Profile to GLB Viewer Link
- Pass player ID and display name from the appearance editor to the 360-degree GLB viewer.
- Display identity and explicit reference-model status in the viewer to avoid implying the sample GLB is the actual player's model.
- No save schema or save data mutation.

## Phase 37 — Body Morph Authoring Pipeline
- Audited the two bundled GLBs: both have a skinned mesh but no morph targets and no embedded animations.
- Added an experimental Blender helper to create separate heuristic body shape keys on a copied/imported GLB.
- Added usage and limitations documentation. Original GLBs and save data remain unchanged.
- Blender execution and Android validation are pending.

## Phase 60 — ML Trend & Records
- Added native cumulative-points trend chart and club season records to the season summary.
- Derived all values from played fixtures in the existing save data; no save format changes.

## Phase 64 — Main UI parity foundation
- Preserve exact text sizing, spacing, and corner radii in shared native UI primitives; remove global normalization that distorted reference dimensions.
- Added a parity audit note identifying remaining shell/chrome and WebView gaps.

## Phase 74 — Transfer & Contract Polish
- Expanded transfer-market search matching to player name, position, and club name.
- Preserved native transfer/contract repositories and `.Xsave` structure.
## Phase 149 — SKL Structure Preflight

Added read-only structural observations for all seven supplied SKL files, including candidate record-span arithmetic and bone-name-like string extraction. This phase explicitly does not decode hierarchy/transforms or authorize GLB conversion. See `PHASE149_SKL_STRUCTURE_PREFLIGHT.md` and its JSON report.

## Phase 150 — SKL / FMDL name correspondence audit
- Added read-only exact-name comparison across 7 external SKL files and 126 FMDL files.
- Recorded best SKL companion candidates for each FMDL asset.
- Representative complete name overlaps: arm.fmdl → body.skl (20/20), facial.fmdl → face.skl (33/33), eye.fmdl → face.skl (2/2).
- Extended FMDL preflight output with embedded bone names for downstream analysis.
- No SKL record order, hierarchy equivalence, transforms, bind pose, GLB, or APK claims are made.

## Phase 151 — Static GLB Export Probe
- Added experimental static-geometry FMDL-to-GLB exporter.
- Added one preflight GLB reference asset from `common/arm.fmdl` (1,690 vertices / 3,146 triangles).
- Validated GLB round-trip geometry with trimesh.
- Documented blockers: SKL decoding/skinning, FTEX/material conversion, complete player assembly, missing Filament viewer implementation in this source snapshot, and unavailable Android build toolchain.
- Native release-contract tests: 9/9 passed. Full backend suite: 128/129; one stale hard-coded APK filename assertion remains documented and unchanged.

## Phase 154 — Static component assembly probe
- Added `reference_component_assembly.glb` from the 13 previously validated static component GLBs.
- Round-trip validated 21 geometries, 16,640 vertices, and 29,220 triangles.
- Explicitly marked as a reference-only static assembly, not a complete or skinned player.

- Phase 155: exported and round-trip-validated 19 additional static FMDL body/clothing component GLBs; added per-asset SHA-256 manifest. These remain reference meshes, not complete skinned player models.

## Desember 2026 — ML entry & chrome parity (belum di-build / belum diuji perangkat)
- Baru `KxMlEntry.java`: layar Menu ML, Game baru (liga + grid klub), Simpanan (5 slot + otomatis + cadangan sebelum memuat). Warna dari tema KxUi.
- `GameShell`: kerangka khusus Master League (rel samping 6 grup, bilah atas dengan tab grup, Lanjut, dock bawah di potret).
- `KxMasterLeague.home()`: kartu laga, peluang, 6 kotak statistik, strip laga mendatang, kolom hasil terakhir/fans.
- `CareerScreens.backup()` juga mengisi slot "Simpan otomatis".
- `KxMasterLeague.squad()` lanskap: lapangan kiri + tabel cadangan (Posisi · Pemain · OVR) kanan, label rata-rata rating di lapangan.
- Baris cadangan Skuad memakai PlayerPhotoView (foto hasil sinkron PESDB, sama dengan kartu lapangan).

## ML UI parity tahap 1 (rangka & tab) — mengikuti screenshot ml.zip
- Lambang klub di rel/bilah atas kini membuka grup Klub (Ikhtisar, Skuad, Pemain, Kontrak, Penghargaan, Taktik); grup Beranda hanya "Ikhtisar".
- Grup Musim: Klasemen, Jadwal, Papan statistik, Liga, Europe, Ringkasan (menggantikan Musim/Laporan lama).
- Rel: label "Saya" menjadi "Me". Belum dikompilasi/diuji di perangkat.
- Tahap 1b: sub-tab Transfer (Pasar/Scouting/Daftar jual/Pemain bebas transfer/Riwayat), Perkembangan (Rencana mingguan/Latihan individu/Catatan perkembangan/Akademi) dan Keuangan (Ikhtisar/Gaji/Riwayat) dipindah dari dalam halaman ke bilah tab atas.
- Tahap 1c: tab Sponsor di Keuangan (kontrak dari club.sponsors bila ada; pendapatan sponsor per musim dari buku kas). Nama field kontrak sponsor belum diverifikasi terhadap save asli.
- Tahap 1d: grup Me kini berisi Beranda (profil pelatih), Dompet, Editor (aksi cepat). Taruhan dan Kursus belum ada (butuh logika & skema save baru).
- Tahap 1e (berdasarkan save HTML contoh): Sponsor diturunkan dari pendapatan sponsor bulanan x12, dibagi 50/30/20 (jersey/produsen/stadion); tab Kursus (hanya baca) di grup Me.
- Tahap 2: Jadwal punya segmen Hasil (daftar pekan + skor semua liga) dan Kalender (tampilan lama). Segmen Laporan laga belum ada (butuh data statistik per laga dari server).


## Audit Keuangan — proteksi saldo pelatih
- Audit awal membandingkan layar native dengan referensi legacy dan repository keuangan.
- Ditemukan `NativeCareerRepository.setWalletBalance()` belum memanggil `guardWrite()`, berbeda dari `setBudget()`. Ditambahkan pemeriksaan read-only sebelum mutasi saldo pelatih.
- Perubahan kode: `4f1289bc59c6b03ec4606f6b442a623789144ca4`.
- Status: perubahan repository tersimpan di `KeeyX-Update`; build dan tes setelah perubahan ini masih perlu diverifikasi. Belum ada perubahan pada `main`.


## Audit Pelatih & Trofi — proteksi read-only
- Menambahkan `guardWrite()` di awal `setCoachName()`, `setCoachAttribute()`, `maxCoach()`, dan `toggleTrophy()` agar save yang terkunci ditolak sebelum objek JSON diubah di memori.
- Perubahan hanya pada branch `KeeyX-Update`; belum menjalankan CI/build untuk commit ini.

- Added regression coverage proving coach name/attribute/max-coach and trophy mutations reject future-schema read-only saves before changing stored meta; CI/build not yet run for this test commit.

- Hardened early read-only guards for health recovery, world-record synchronization, archive cleanup, and squad writes; added regression tests asserting rejected operations leave the entire save JSON and dirty state unchanged. CI/build not yet run for these changes.


## Audit lanjutan — proteksi seluruh jalur mutasi pemain & skuad
- Hasil CI run #1180 menunjukkan kompilasi test gagal karena interface helper `ReadOnlyMutation` belum dideklarasikan; ini kegagalan kompilasi test, bukan kegagalan kompilasi aplikasi.
- Menambahkan deklarasi helper tersebut dan memperluas regresi read-only untuk operasi bulk pemain (boost, CA/PA, kontrak, umur), nomor punggung, serta perubahan skuad/formasi.
- Menambahkan `guardWrite()` di awal seluruh operasi tersebut agar save read-only ditolak sebelum pemrosesan/mutasi.
- Perubahan berada di `KeeyX-Update`; CI baru perlu dijalankan untuk memverifikasi perbaikan. `main` tidak diubah.


## Audit lanjutan — snapshot JSON untuk akses baca save terkunci
- API baca `metaKeysHolder()`, `metaObject()`, `metaArray()`, dan `playerView()` kini mengembalikan salinan terpisah ketika save berada dalam mode read-only.
- Mode save normal tetap mempertahankan perilaku objek hidup yang dipakai alur edit lama; seluruh mutasi resmi tetap melewati `guardWrite()`.
- Menambahkan tes yang mencoba mengubah snapshot coach, honors, meta, dan player; root save harus tetap identik dan tidak menjadi dirty.
- Verifikasi CI untuk commit ini masih menunggu.


## Audit akses dokumen & ringkasan — proteksi read-only
- `summary()` dan `ratingRows()` kini memberi snapshot pada save read-only.
- `document()` kini mengembalikan dokumen hasil parse ulang saat read-only; mutasi melalui `getData()` atau `getTables()` tidak lagi menyentuh dokumen asli.
- Save yang boleh diedit tetap menerima objek aslinya agar alur ekspor/edit lama tidak berubah.
- Tes read-only diperluas untuk seluruh jalur tersebut; verifikasi CI masih menunggu.


## Audit cloud save — validasi envelope .Xsave
- Upload cloud kini memvalidasi payload dengan reader ketat readXsave(); header gzip saja tidak cukup.
- Download cloud diverifikasi checksum dan revisinya, lalu struktur envelope dan schema save diperiksa sebelum byte diteruskan ke pemanggil.
- Tes regresi menolak payload legacy 73ml-save yang hanya dikompres gzip, envelope asing, dan byte non-gzip.
- Autosave internal terenkripsi Keystore tetap merupakan format privat perangkat, terpisah dari file ekspor .Xsave.

## Catatan persyaratan UI, mode, VIP dan Non-VIP (21 Desember 2026)
- Mencatat arah redesign UI: realistis dan premium, panel solid hitam/navy, aksen tenang, fotografi pemain/stadion natural, tipografi profesional, tanpa glow/neon berlebihan atau transparansi global.
- Menegaskan urutan kerja: audit dan redesign seluruh UI native Android Java terlebih dahulu; pekerjaan mesin/renderer 3D setelah tahap UI.
- Menetapkan tiga mode terpisah: ML Offline (`.Xsave`), Liga Online (data server-authoritative), dan All Rank Online (ranking/statistik server). Progres, saldo, dan statistik antarmode tidak boleh tercampur.
- Menegaskan VIP dan Non-VIP sebagai persyaratan wajib. Non-VIP tetap dapat memainkan fitur inti dengan tema standar dan batas musik Non-VIP; VIP mendapat kustomisasi tema serta playlist, equalizer, kontrol volume, overlay mengambang, dan pemutaran background sesuai entitlement.
- Hak VIP, masa aktif, Wallet, dan pembayaran harus diverifikasi server. VIP tidak boleh merusak fairness kompetisi.
- Rincian lengkap dan batas verifikasi dicatat di `STATUS_CHECKPOINT.md`. Catatan ini bukan klaim bahwa seluruh UI atau fitur telah selesai diimplementasikan.

## PHASE356 — Audit awal UI premium dan tiga mode (21 Desember 2026)
- Menambahkan `docs/phases/PHASE356_PREMIUM_UI_AND_MODE_AUDIT.md` berdasarkan pemeriksaan `GameShell`, `GameScreens`, `MainActivity`, tema, dan VIP gate.
- Temuan utama: navigasi tiga mode belum eksplisit; X LEAGUE dan X MAJESTY masih tergabung dalam halaman Online; dashboard ML masih memakai hero acak dan efek radial glow; daftar benefit VIP masih menyebut musik sebagai Gratis, tidak sesuai keputusan produk terbaru.
- Tema Free Black Titanium dan tema kustom VIP sudah memiliki fondasi kode; sumber entitlement VIP terpusat dan tidak berasal dari metadata save.
- Catatan audit mengarahkan tahap berikutnya: pemilih tiga mode, dashboard X LEGACY, pemisahan X LEAGUE/X MAJESTY, lalu sinkronisasi tampilan benefit dan gate VIP/Non-VIP.
- Teks All Rank yang menyebut taruhan harus diganti dengan sistem poin/biaya kompetisi non-taruhan; tidak boleh ada mekanik mempertaruhkan saldo/aset.
- Ini dokumen audit awal, bukan klaim redesign telah selesai. Build/perangkat belum diverifikasi untuk perubahan UI ini; `main` tidak disentuh.

## 2026-12-21 — X LEGACY dashboard pass
- Reordered the offline career home around a featured player, the next scheduled fixture, and the latest completed result.
- The fixture card opens the season schedule; the recent-result card opens match history/schedule.
- Existing club summary, save safety notice, club switching, quick actions, and save guidance remain in place.
- UI implementation only; build, unit tests, and device rendering are not yet verified.


## 2026-12-21 — Perbandingan performa klub antarmusim
- Menambahkan panel Riwayat Performa Klub pada layar Statistik.
- Panel membandingkan jumlah laga dengan snapshot aktual, menang/seri/kalah, serta gol memasukkan/kebobolan untuk musim aktif dan arsip musim.
- Sumber arsip memakai meta `my_league_history_<season>`; snapshot harus valid, melibatkan ID klub yang tersimpan pada musim tersebut, dan memiliki provenance `team_stats=actual`.
- Tidak merekonstruksi statistik untuk musim lama yang tidak memiliki snapshot; arsip .Xsave hanya dibaca.
- CI untuk perubahan ini masih menunggu verifikasi.


## 2026-12-22 — Penguatan riwayat performa klub
- Memisahkan agregasi statistik klub antarmusim ke `ClubSeasonStats` agar bisa diuji terpisah dari UI.
- Menambahkan poin turunan 3/1/0 dan selisih gol ke ringkasan per musim.
- Menambahkan test agregasi laga kandang/tandang dan pengecualian snapshot simulasi, rusak, serta klub yang tidak terkait.
- CI untuk perubahan ini masih menunggu verifikasi.


## 2026-12-22 — Validasi arsip dan laju performa antarmusim
- Agregator `ClubSeasonStats` kini menolak state arsip bila identitas musim atau klub di dalam state tidak cocok dengan argumen agregasi.
- Riwayat performa klub menampilkan poin per laga serta rata-rata gol memasukkan dan kebobolan per laga, dihitung hanya dari snapshot aktual valid.
- Menambahkan unit test untuk ketidakcocokan identitas musim dan klub arsip.
- Perubahan menunggu verifikasi CI terbaru; `main` tidak disentuh.


## 2026-12-22 — Form lima laga pada riwayat antarmusim
- Riwayat performa klub menampilkan form lima pertandingan aktual terakhir per musim dengan kode M/S/K.
- Urutan ditentukan dari nomor pekan, bukan urutan iterasi JSON; snapshot simulasi, rusak, dan round tidak valid dikecualikan.
- Menambahkan unit test untuk urutan kronologis dan pembatasan lima hasil terakhir.
- Menunggu CI terbaru untuk verifikasi kompilasi dan unit test; `main` tidak disentuh.


## 2026-12-22 — Pertahankan nama klub pada riwayat musim arsip
- Panel perbandingan antarmusim kini menampilkan nama klub yang tersimpan di ringkasan karier saat arsip dibuat, bukan selalu nama dari data dunia terkini.
- Arsip lama tanpa nama historis memakai fallback yang sudah tersedia.
- Menambahkan assertion bahwa nama klub ikut dipertahankan dalam metadata ringkasan arsip.
- Menghapus komentar dokumentasi ganda pada panel riwayat antarmusim.
- Perubahan menunggu CI; hanya branch KeeyX-Update yang diubah.


## 2026-12-22 — Validasi identitas ringkasan karier pada arsip
- Arsip musim menolak career_summary dengan season/team yang tidak cocok dengan identitas arsip.
- Nama klub historis hanya ditampilkan bila identitas ringkasan cocok dengan musim dan klub arsip.
- Menambahkan unit test untuk identitas ringkasan yang tidak cocok.
- Perubahan menunggu CI terbaru; hanya branch KeeyX-Update yang diubah.

## 2026-12-22 — Uji round-trip arsip musim pada .Xsave
- Menambahkan pengujian ekspor dan impor ketat `.Xsave` untuk memastikan metadata arsip musim tetap utuh.
- Pengujian memverifikasi identitas musim/klub serta nama klub historis di `career_summary`.
- Pengujian ini melengkapi cakupan round-trip snapshot statistik pertandingan yang sudah ada.
- Perubahan hanya pada branch KeeyX-Update; menunggu CI terbaru.

## 2026-12-22 — Uji persistensi arsip musim
- Menambahkan pengujian tingkat repository untuk proses arsip musim lengkap, termasuk penyimpanan metadata ke save.
- Memastikan pemanggilan arsip berulang pada musim/klub yang sama bersifat idempoten dan tidak menggandakan atau menimpa arsip.
- Memastikan arsip yang sudah ada dengan identitas musim/klub berbeda ditolak.
- Perubahan hanya pada branch KeeyX-Update; menunggu CI.


## 2026-12-24 — Stabilitas pemutar replay pertandingan
- Memisahkan playback clock replay ke `MatchReplayTimeline` yang dapat diuji di JVM.
- Replay yang mencapai frame akhir berhenti; menekan Putar dari akhir memulai lagi dari frame nol. Pause/resume pada posisi tengah, seek, pembatas kecepatan 0.25–4×, dan batas elapsed time tetap terjaga.
- Surface replay memperbarui label menjadi Putar saat selesai dan menghentikan animasi saat dilepas dari window.
- Recorder mengabaikan snapshot pertama sebagai baseline agar "Sepak mula" tidak tercatat sebagai event palsu; event gol sesudah baseline hanya tercatat sekali.
- Watch dan Skip tetap memakai simulasi AI yang sama; replay disimpan di app-private storage dan dapat dibuka melalui Replay tersimpan.
- Tes Native, backend, dan Release build untuk checkpoint `9a58cc18d4dd8a3cc20dbf253e0dc4f040826f8e` seluruhnya SUCCESS. Run #2242: https://github.com/keeyx666/Native-Project/actions/runs/51476143371 ; Build #743: https://github.com/keeyx666/Native-Project/actions/runs/51476143447 .
- APK Release #743 berukuran 73,827,446 byte dengan SHA-256 `1ded90ca8e5ecee19f2fb0cb49cb08fc5cd9e433d8fd3a9be1dd576a33bc8aae`; checksum cocok dengan `SHA256SUMS.txt` di artifact.
- Batas: belum ada validasi perangkat Android fisik; model match tetap procedural blockout, bukan rig PES18 produksi. Aksesori/tato masih metadata dan belum dirender di pemain pertandingan.


## 2026-12-24 — Audit UI, kontrol musik/volume, dan splash adaptif
- Area artwork dan player visual kini benar-benar dipasang pada hierarki panel Musik. Model Kaset menjadi default saat preferensi belum dipilih; model yang dipilih berlaku pada panel dalam aplikasi dan floating control luar aplikasi.
- Pemilih model tersedia di Pengaturan → Kontrol → Tombol Musik dan langsung di panel pemutar. Fallback pada refresh disamakan ke `cassette` agar tidak kembali ke Vinyl.
- Pengaturan tombol Musik dan Volume disatukan melalui Pengaturan → Kontrol. Perubahan model, ukuran, visibilitas, bentuk dan mode warna memperbarui tampilan/indikator pilihan.
- Mode warna tombol Volume dipisahkan dengan benar: ikut tema KeeyX, ikut artwork lagu, atau warna pilihan. Polling artwork hanya berjalan saat mode artwork diperlukan.
- Splash memakai ikon KeeyX dan geometri adaptif portrait/landscape; posisi progress/skip mengikuti orientasi, dan foto stadion dipulihkan setelah view dipasang kembali.
- Layar Dana dan Pelatih memakai kartu dua kolom pada landscape; Transfer dan Keuangan memakai pengelompokan landscape yang lebih lega sambil mempertahankan susunan portrait.
- Sinkronisasi audio eksternal menggunakan opt-in Notification Access dan Android MediaSession. Status playback eksternal memicu coast-down kaset; cakupan terbatas pada aplikasi yang menerbitkan MediaSession.
- Build KeeyX #813 / run `51497525970`: **SUCCESS**; Native unit tests #2330 / run `51497525969`: **SUCCESS**. Release APK SHA-256: `2b8256ada92015ebf2b7b4e95b86ee95bf4601789d201643f7dc2e036472fad7`. APK signature v2 verified.
- Belum diverifikasi visual pada perangkat Android fisik; CI tidak menggantikan uji orientasi, cutout, animasi, dan perilaku overlay pada perangkat nyata.
- Perubahan dikerjakan di branch `KeeyX-Update`; `main` tidak disentuh.
