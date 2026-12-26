# ACTIVE CONTINUATION — 26 Desember 2026 (Asia/Jakarta): Gptx selective Staging integration

> This is the active checkpoint for current work. Checkpoints below the divider are retained as historical records; their old branch names are not active branch instructions.

- **Repository:** `keeyx666/Native-Project`
- **Active integration/working branch:** `keeyx-gptx`
- **Staging source reviewed:** `KeeyX-Resend-OTP-Staging` at `352fc7e94660bc690d27bbd58c8197af85f56771`; the source branch itself was not modified by this integration.
- **Current Gptx source HEAD before this documentation refresh:** `6bea67b95e822c9594a01dac19b47ad58298eaec`.
- **Branch boundaries:** do not modify `main`; do not modify or deploy production OTP branch `KeeyX-Resend-OTP` (owned by the OTP agent); do not move this work to `KeeyX-Final`.
- **Governing document:** `docs/KEEYX_FINAL_DEVELOPMENT_RELEASE_DIRECTIVE.md` (24 sections / final release gates).
- **App version:** keep `1.0.0`; do not produce a release APK or claim READY FOR RELEASE before all critical gates and device/signing checks pass.

## Selective integration completed on Gptx

No whole-branch merge was performed because Gptx and Staging have divergent histories and Gptx contains substantial independent Native/PES and website work. Backend, migrations, tests and capacity tooling were selectively integrated. Gptx's website, UI, Native/PES source and workflows were preserved.

- **Midtrans:** `MIDTRANS_SIGNATURE_SECRET_KEY` is distinct from the Server Key. Webhook validation uses SHA-512 with the signature secret and re-queries Midtrans Core API before order settlement. Sandbox remains the default environment.
- **VIP annual price ceiling:** `vip-365d` is capped at **IDR 1,200,000** at Admin catalog update, public catalog response, shared checkout/Wallet lookup, migration 054 data correction, and migration 055 PostgreSQL CHECK constraint. The clean-install seed also uses IDR 1,200,000.
- **Migrations:** ordered runner now registers migrations 001–055. 049–050 are All Rank indexes; 051–053 cover cloud-save revision heads/backfill/legacy-writer synchronization/no-op guard; 054 corrects annual VIP price; 055 enforces the database constraint.
- **Cloud save:** revision-head/CAS implementation, legacy writer synchronization and conflict responses are included with regression coverage.
- **Admin:** email OTP request/verification, memory-only bearer session, and owner-only authenticator setup/confirmation are included. Server-side allowlist and role map remain authoritative. MFA enrollment is not complete until an owner activates it with an authenticator.
- **Capacity harness:** isolated PostgreSQL 16 + loopback SMTP sink; mixed backend, live sync, cloud-save and OTP workloads; route-aware gates and comparison of `PG_POOL_MAX=10` vs `20`. The Gptx workflow is scoped to `keeyx-gptx`; no production deployment is involved.
- Android `NativeEmailOtpApiClient.java` and its test were already identical between Gptx and Staging and were deliberately not recopied.
- Gptx website ID/EN, navy/cyan theme, navigation, Telegram support, VIP preview, and both slogans remain intact. Gptx Native/PES workflows, manual Release workflow, and version 1.0.0 remain unchanged.

## Verified CI / benchmark evidence

- **Backend tests + PostgreSQL 16 clean install — SUCCESS:** run [51950526931](https://github.com/keeyx666/Native-Project/actions/runs/51950526931), on code HEAD `6bea67b95e822c9594a01dac19b47ad58298eaec`. The backend test suite passed; the empty PostgreSQL 16 database applied migrations through 055; schema tests confirmed the annual cap constraint rejects an attempted update to IDR 1,200,001.
- **Native unit tests — SUCCESS:** run [51950527004](https://github.com/keeyx666/Native-Project/actions/runs/51950527004), on the same HEAD. Repository hygiene audit, JVM tests, PESDB tooling tests, Debug APK compilation, cloud `.Xsave` validation, backend syntax, and All Rank contract checks passed.
- **Capacity comparison — SUCCESS:** run [51950368888](https://github.com/keeyx666/Native-Project/actions/runs/51950368888), using the capacity-affecting code present on Gptx (the later difference from current HEAD is a documentation-only comment in `.env.example`). All capacity/integrity gates completed and synthetic load was tested at 100, 300, 500 and 1,000 VUs.
  - At 1,000 VUs with pool 20: live-sync p95 **381.1 ms**; mixed-backend p95 **653 ms**; cloud-save round-trip p95 **2,451 ms**; OTP full-flow p95 **2,929.6 ms**; no request failures.
  - Pool 10: OTP full-flow p95 **3,449.4 ms**, above the 3,000 ms gate, although no request failures occurred. Pool 20 was the only configuration that passed every gate.
  - Cloud-save concurrency: 24 simultaneous attempts, 1 winner and 23 expected revision conflicts; no unexpected responses. Legacy/new writer synchronization and head backfill tests passed.
  - **Capacity result:** pool 20 is the recommended benchmark profile only when real PostgreSQL connection headroom supports it. The application's source default remains 10; no Railway or production pool variable was changed by this source integration.
  - This is a synthetic isolated PostgreSQL 16 benchmark using a localhost SMTP sink. It is not proof of real inbox delivery, physical-device sign-in, production Railway capacity, or a 300–500 user production SLO.

## Active release gaps / next work

1. Complete a real Staging email OTP delivery/verification and have the owner activate TOTP MFA. Never ask the user to send OTPs, TOTP codes, secrets or access tokens in chat.
2. Complete Midtrans Sandbox checkout and webhook tests for settlement, pending, expire, cancel, duplicate notifications and status-refresh reconciliation. No Production activation or real-money transaction was done.
3. Continue the full directive's feature/device regression; no physical Android-device verification is claimed.
4. PESDB Release Data Pack 0.3.0 mapping release and Android validation path are documented/CI-tested; physical-device pack install/refresh remains outstanding. DT10 identity tables (Player/Team/Assignment) are validated, while seven remaining DT10 tables and detailed player-attribute semantics remain unvalidated.
5. PHASE399 source animation inventory is documented; production face deformation remains blocked. PHASE400 remains **PARTIAL**: 3D bind/ASK semantics, seven priority transforms, real-GANI-driven 2,258-vertex deformation and mesh-boundary continuity are not proven. Do not promote candidate assets to production.
6. **PHASE401 — PARTIAL / RELEASE BLOCKER:** `onlineMatchResult()` derives statistics, rewards and All Rank points from matching client-submitted reports. The Android client sends a goals array, not a signed replay/event trace; two colluding clients can submit the same fabricated result. `simulateScheduledFixture()` only handles automatic scheduled fixtures and is not used to verify user-played reports. `validateCompetitiveSave()` passes `serverVerifiedRoster: false` unconditionally, so eligibility is fail-closed but the feature is incomplete. Chat report/block/remove/mute exists; a full account ban/suspension/history/session-revocation/appeal lifecycle was not found. See `docs/phases/PHASE401_ONLINE_RESULT_AUTHORITY_ANTI_CHEAT_AND_MODERATION_AUDIT.md`. Do not claim server-authoritative match results, complete anti-cheat/competitive-save, or full ban/appeal readiness.
7. Complete backup/restore drill, gameplay/physics/AI review, full bilingual coverage and device-level regression before any READY FOR RELEASE declaration.
7. Do not perform a whole-branch merge, release build, production deployment or modification of protected branches as part of this checkpoint.

**Production safety:** this work changed source on `keeyx-gptx` only. `main`, `KeeyX-Resend-OTP`, `KeeyX-Resend-OTP-Staging`, and `KeeyX-Final` were not changed by this integration batch.

---

# ACTIVE CONTINUATION — 25 Desember 2026 (Asia/Jakarta)

- **Repository:** `keeyx666/Native-Project`
- **Branch kerja aktif:** `KeeyX-Claude`. Semua perubahan lanjutan hanya di branch ini.
- **Batas mutlak:** jangan ubah `main`; jangan pindahkan pekerjaan ke branch lain tanpa instruksi.
- **Code checkpoint:** `0ad54cf41815fd1c4fb5dcc92c4e0c895ef50712` (termasuk perbaikan power shutdown).
- **Latest repository-audit checkpoint:** `29574bce406db247b46c0606e3eaa6f7dc1ca4d9` (audit script dan seluruh CI terverifikasi).
- **Branch comparison:** `KeeyX-Claude` ahead **1,776**, behind **0** terhadap `main`. `main` tidak disentuh.
- **Build KeeyX #1000 — SUCCESS:** [run 51710666500](https://github.com/keeyx666/Native-Project/actions/runs/51710666500). Unit test Release, APK Release, signature verification, R8 mapping, dan diagnostics artifact upload lulus.
- **Native Unit Tests #2932 — SUCCESS:** [run 51710714657](https://github.com/keeyx666/Native-Project/actions/runs/51710714657). Audit repository 15/15, JVM unit tests, PESDB Release Data Pack tests, Debug APK compile, cloud `.Xsave` validation, backend syntax, dan All Rank contract tests lulus.
- **Release diagnostics artifact:** ID `17818368467`, `KeeyX-1.0.0-release-diagnostics`, 62,925,942 bytes.
- **Native test report:** ID `17819441174`, 152,590 bytes.

## Audit dan perbaikan yang sudah masuk

- Dihapus tiga salinan kelas UI yang men-shadow kelas produksi di `app/src/test/java/com/keey/x/`: `KxMasterLeague.java`, `KxMlReport.java`, dan `KxMlTransfer.java`. Tes navigasi Master League kini menguji kelas produksi sesungguhnya.
- Dihapus delapan file Python `.pyc` dari `tools/pes_model/__pycache__/`; `.gitignore` sekarang mengabaikan `__pycache__/` dan `*.py[cod]`.
- `tools/scripts/final_audit.py` kini memeriksa kelas test yang men-shadow produksi, cache Python, XML Android, identitas paket, workflow release/test, bridge hybrid yang aktif, listener klik kosong, dan jalur shutdown power. Audit **15/15 lulus**.
- `.github/workflows/test-native.yml` menjalankan audit statis tersebut sebelum unit tests.
- README build diperbaiki: workflow `Build KeeyX` menghasilkan APK Release bertanda tangan; `Native unit tests` menjalankan tes dan kompilasi Debug.
- Tombol power sekarang menghentikan `MusicPlaybackService` dan `VolumeService`, menutup task, lalu mengakhiri proses. Menghapus task dari Recent Apps tetap tidak otomatis mematikan tombol volume.
- Pemeriksaan statis menemukan 317 listener klik pada 10 kelas UI utama; tidak ditemukan callback kosong. Tes navigasi shell dan Master League lulus setelah salinan kelas test dihapus.
- Arsip `baseline/legacy-hybrid`, `source-reference`, dan ikon branding/resource yang memang dipakai tetap dipertahankan; tidak dihapus hanya karena nama/isi tampak mirip.

## Batas verifikasi yang masih berlaku

- CI membuktikan kompilasi, tes otomatis, kontrak navigasi, dan paket Release bertanda tangan.
- **Belum ada uji fisik langsung pada perangkat Android.** Pemeriksaan sentuh, layout portrait/landscape, split-screen/freeform, cutout/system bars, playback/audio output, serta alur UI nyata tetap perlu regresi perangkat.
- Jangan mengklaim uji fisik telah dilakukan. Lanjutkan dari checkpoint di atas tanpa mengulang pembersihan dan audit yang sudah lulus.
---

# KeeyX Native — Checkpoint 24 Desember 2026: X Universe portal + portrait binding

- Repository: `keeyx666/Native-Project`; branch kerja `KeeyX-Update`. **Jangan ubah `main`.**
- Source checkpoint: `4b4f05dfdf628958f8379686488bebca1f70d4cc`.
- Branch comparison: **1,426 ahead, 0 behind**; baseline `main` tetap `bdd0a09a88b1a693df15076ee48631c45f6a3367`.
- **Build KeeyX #827 — SUCCESS**: run `51501782909`. Unit test, Release APK build, signature/R8 verification, dan artifact upload lulus.
- **Native unit tests #2347 — SUCCESS**: run `51501782844`. JVM tests, Debug APK compile, cloud `.Xsave` validation, backend syntax, dan All Rank contract tests lulus.
- Release diagnostics artifact: `17733054437` (`KeeyX-1.0.0-release-diagnostics`, 62,844,448 bytes; ZIP digest `6ae3794a327031a9a1a0efa59ec5df3fc5a158c1ae98fda0e281042e65cbd26e`).
- APK `KeeyX-1.0.0.apk`: 73,880,916 bytes; SHA-256 `8068f571df40e82dec1b097f4dafc65e36bad308fe4efe2e7efbbfeb8e003608`. Hash cocok dengan `SHA256SUMS.txt` pada artifact. Local file: `/mnt/data/KeeyX_Build_827/KeeyX-1.0.0.apk`.

## UI X Universe
- Main shell now exposes **one clearly labelled X Universe entry button** beside the KeeyX wordmark. The wordmark itself no longer silently opens the world selector.
- X Universe opens exactly three choices: **X Legacy**, **X League**, and **X Majesty**. The selector has a premium, orientation-adaptive portal layout and three distinct accent identities; there are no extra modes.
- Main home no longer has a direct Master League quick tile. That shortcut is replaced with Susunan XI, keeping entry to the three worlds centralized through X Universe.
- X League and X Majesty have independent headers and no main-shell header/dock. X Legacy continues to use its separate Master League chrome.
- Main shell retains its offline navigation; League/Majesty each return to X Universe through Ganti Dunia/back navigation.

## Pemain / asset boundary
- `GameScreens.avatar()` now passes the verified mapped PESDB provider card ID from `NativeCareerRepository.pesdbCardId()` to `PlayerPhotoView` before loading the internal card ID. This activates the existing local/Data Pack/opt-in automatic photo resolution path where a provider mapping exists.
- If no verified `_pesdb_card_id` or local photo exists, the current avatar remains the branded fallback silhouette. Do not claim every roster player has a real portrait yet.
- Match 3D is still not production-real: `keeyx_native_match.glb` remains the procedural blockout; the player registry still leaves individual `model_id` unset and marks shared model references as pending position/identity validation. A valid real model requires verified PES mesh, rig hierarchy, inverse binds, weights and animation compatibility. Do not replace with an unverified GLB or call it PES-integrated.
- No physical-device visual test has been performed for the X Universe portal or player portraits. CI verifies compilation/tests/package/signature, not screenshot fidelity or actual network photo availability.

# KeeyX Native — Status Checkpoint 24 Desember 2026

## Status terkini (24 Desember 2026 — UI, audio controls, dan splash audit)

- Repository: `keeyx666/Native-Project`; branch kerja: `KeeyX-Update`. Jangan pernah ubah `main`.
- Latest source-code checkpoint: `1f19948a0db71943d5f5e1ab3e6ba38cde58999e`. Branch comparison: **1.409 ahead, 0 behind**; `main` tetap tidak disentuh (baseline `bdd0a09a88b1a693df15076ee48631c45f6a3367`).
- **Build KeeyX #813 — SUCCESS**: run `51497525970`. Release APK berhasil dibangun, verifikasi tanda tangan dan R8 mapping lulus, artefak terunggah.
- **Native unit tests #2330 — SUCCESS**: run `51497525969`. JVM tests, Debug APK compile, cloud `.Xsave` validation, backend syntax, dan All Rank leaderboard contract semuanya lulus.
- Release artifact ID `17732176927`; file APK `KeeyX-1.0.0.apk` (73.864.532 byte). SHA-256 APK `2b8256ada92015ebf2b7b4e95b86ee95bf4601789d201643f7dc2e036472fad7` cocok dengan `SHA256SUMS.txt` dalam artifact. APK Signature Scheme v2 **true**; signer certificate SHA-256 `9a185fcda54fb30c40ce40250a3b19ee0b72f9f9c5529bab811c07f2a7779d85`.
- APK hasil unduh dan verifikasi lokal: `/mnt/data/KeeyX_Build_813/KeeyX-1.0.0.apk`.

### Perubahan UI yang masuk

- `KxMusicOverlay.java`: area artwork dan komponen visual kaset benar-benar dipasang ke hierarki panel musik; pemilih model ditampilkan di panel; pilihan yang sama berlaku untuk panel di dalam aplikasi dan floating control luar. Fallback model di semua jalur refresh disamakan ke `cassette`, sehingga tidak kembali ke Vinyl saat refresh.
- `KxMusicBubble.java`: model floating control luar menerima perubahan preferensi secara langsung. Artwork dan status lagu dibaca dari snapshot musik yang sama.
- `GameScreens.java`: halaman **Pengaturan → Kontrol** menjadi pintu untuk pengaturan tombol Musik dan Volume. Pilihan model Musik, bentuk/warna Volume, dan indikator pilihan diperbarui langsung. Mode warna Volume mengikuti tema KeeyX atau artwork hanya saat mode terkait dipilih.
- `KxSplash.java`: lockup logo dan wordmark adaptif portrait/landscape; progress dan skip hint mengikuti orientasi; bitmap stadion dipulihkan bila view dilepas dan dipasang kembali saat rotasi.
- `CareerScreens.java`: halaman Dana dan Pelatih memakai dua kolom di landscape, tetap bertumpuk di portrait.
- `GameScreens.java`: halaman Transfer dan Keuangan memakai pembagian dua kolom yang lebih lega di landscape, mempertahankan urutan vertikal di portrait; reparenting section dilakukan secara eksplisit.

### Sinkronisasi audio eksternal

- `ExternalMediaSessionListener` sudah terdaftar sebagai Notification Listener Service. Setelah pengguna mengaktifkan **Notification Access** di pengaturan Android, layanan mengamati status playback MediaSession dari aplikasi lain (tidak membaca isi notifikasi) dan mengirim status eksternal ke `KxMusicAnimationClock`.
- Saat sesi media eksternal aktif, animasi kaset KeeyX yang sedang bergerak melakukan coast-down; ketika sesi eksternal berhenti, animasi lokal dapat bergerak kembali. Tes `KxMusicAnimationClockTest.externalAudioPausesCassetteAndResumesLocalPlayback` mencakup transisi tersebut.
- Batasan: hanya aplikasi yang menerbitkan Android MediaSession yang dapat dideteksi. Jangan mengklaim sinkronisasi universal untuk setiap aplikasi/audio source. Izin Notification Access bersifat opt-in dan penjelasan izin ditampilkan sebelum pengguna membuka pengaturan Android.

### Verifikasi dan batasan

- CI Release dan Native Tests sudah lulus pada source checkpoint di atas. APK sudah diverifikasi checksum dan signature.
- **Belum diuji langsung pada perangkat Android fisik**: visual portrait/landscape, cutout, ukuran/posisi floating button, coast-down kaset, dan perpindahan antar-aplikasi. CI tidak menggantikan pemeriksaan visual perangkat.
- Perubahan ini tidak mengubah format atau isi `.Xsave`, aturan ekonomi/karier, entitlement VIP, maupun kontrak Online League/All Rank.
- Telegram credit tetap di luar scope.

---

# KeeyX Native — Checkpoint 18 Desember 2026 (tahap 22: sisa tab Pemain disamakan dengan index)

## Status verifikasi (baca dulu)
- BELUM dikompilasi Gradle dan BELUM diuji perangkat (tidak ada Android SDK). `javac` pada GameScreens.java: tidak ada galat sintaks; sisa galat hanya kelas Android/org.json yang tidak ada.

## Tahap 22: Klub > Pemain
- Pilihan urut kini sama dengan index: Squad, Usia, CA, PA, Gaji, Habis, Main, Gol, Assist, Skill, Nomor, Posisi, Cedera, Nama. Arah bawaan mengikuti SORT_ASC index (Squad/Usia/Nama/Nomor/Habis/Posisi naik; lainnya turun).
- Tag jenis kartu (Standard / Big Time / Epic / Highlight / Show Time / Trending, warna seperti TYPE_COL) di bawah baris posisi, sebelum tag "cedera". Hanya dari awalan ID kartu (guessType); override/katalog index belum ada.
- Peringatan "N kartu bernama sama (ganda)" di atas daftar (hanya tanpa pencarian).
- Belum: tombol "+ Tambah" dan "Hapus ganda". Keduanya butuh penghapusan/penambahan kartu yang membersihkan squad_data dan meta lain (purgeCard/squadAdd di index); repo native belum punya API itu, jadi tidak dikerjakan tanpa kompilasi/uji.

---

# KeeyX Native — Checkpoint 18 Desember 2026 (tahap 19: tab Pemain disamakan dengan index)

## Status verifikasi (baca dulu)
- Perubahan tahap 19 BELUM dikompilasi Gradle dan BELUM diuji perangkat (tidak ada Android SDK). `javac` pada GameScreens.java: tidak ada galat sintaks; sisa galat hanya kelas Android/org.json yang tidak ada.

## Tahap 19: Klub > Pemain (padanan vPlayers index.html)
- `GameScreens.playersTable()` ditulis ulang: tabel diganti daftar kartu (`playerCard`): foto 46x62, nama, chip posisi + umur + negara, tag "cedera", statistik Main/Gol/Assist, nomor punggung + kaki (param 43), dan baris "Detail  CA x · PA y · Skill n/5 ›". Kartu ditekan = editor pemain.
- Kolom cari (nama, posisi, negara, ID kartu; jalankan dengan tombol cari di keyboard), pilihan urut ditambah "Squad" (bawaan, seperti index), tombol arah ↓ Turun / ↑ Naik (bawaan arah per kunci mengikuti index: Squad/Usia/Posisi/Habis/Nomor naik, lainnya turun).
- Pengelompokan Starters / Substitutes / Reserves dengan jumlah (hanya tanpa pencarian, seperti index); teks "N kartu pemain." di bawah.
- Belum ada (index punya): chip gaya main (PS1/PS2), lingkaran kondisi form A–E, ganti nomor punggung dari kartu, tombol "+ Tambah", peringatan kartu ganda + "Hapus ganda", tag jenis kartu. Garis putus-putus di atas baris Detail diganti garis tipis.
- Status kolom lama (Starter/Cadangan/Reserve, Level) tidak ditampilkan lagi; pengelompokan menggantikannya.

## Sisa selisih terhadap index (hasil croscek, belum dikerjakan)
- Game (vGame, papan token + daftar Substitutes/Reserves dengan urut Status/Lelah): native punya `squad()`/PitchView, kolom Status (form A–E) dan Lelah belum ada di daftar.
- Keuangan (vMoney): index punya "Nilai baru" + +100 jt/+1 M/+10 M/−100 jt; native di Keuangan > Dana (tidak dibandingkan baris per baris).
- Pelatih (vCoach): index slider 0–90 langsung di halaman + "Maksimalkan semua"; native: bilah + tombol Edit pelatih (dialog).
- Sejarah (vHist): index tabel Mus/Pos/Poin/M-S-K/Gol/Top skor/Trofi + kartu Bersihkan (ukuran gzip, daftar item); native: Penghargaan (ruang trofi, tren) + Editor > Bersihkan.
- "Ganti klub", kartu "Save di folder", splash gaya index.

---

# KeeyX Native — Checkpoint 18 Desember 2026 (tahap 18: layar depan disamakan dengan index)

## Status verifikasi (baca dulu)
- Perubahan tahap 18 BELUM dikompilasi Gradle dan BELUM diuji perangkat (tidak ada Android SDK).

## Tahap 18e: logo klub di semua kartu mengambang, termasuk overlay musik
- Satu komponen logo (`KxCornerLogo`, lebar 58%, geser 9% kanan / 12% atas, opasitas .26, memudar ke kiri, dipotong sudut kartu, hanya VIP) kini dipakai di: popup/dropdown (`KxDialog`), toast (`KxToast`), panel mengambang Pengaturan/Mode tampilan (`KxPanels`), overlay musik dalam aplikasi dan panel musik di atas aplikasi lain (`KxMusicOverlay`, dipakai juga oleh `KxMusicPanelActivity`), serta popup musik kecil di `MainActivity`. Sebelumnya tiap tempat punya ukuran/opasitas sendiri, sebagian tanpa pudar dan tanpa batas VIP.
- Toast di `KxMusicOverlay` kini lewat `KxToast`. Tetap bawaan: `KxMusicBubble` dan `MusicPlaybackService` (latar).
- Popup musik kecil di `MainActivity`: logo ditaruh DI ATAS isi (latar panelnya pekat), tidak bisa disentuh.
- Belum ada logo: layar penuh `LiveMatchView`/`PlayMatchView` (bukan kartu). Belum dikompilasi/diuji perangkat.

## Tahap 18d: toast bergaya index
- `KxToast.java` (baru, pengganti `Toast.makeText`): kartu pekat sudut 12, garis aksen (merah bila pesan berisi gagal/tidak dapat/tidak bisa/tidak valid/error), padding 10/16, lebar maks 90%, tengah bawah 86dp dari dasar, logo klub samar di pojok kanan atas (hanya VIP, hanya bila logo sudah ada di cache). Dipakai di MainActivity, GameScreens, CareerScreens, KxAccount, KxJank, KxMlEntry, LiveOnlineMatch, CrashLog, KxMusicPanelActivity.
- Sengaja tetap `Toast.makeText` bawaan: `KxMusicOverlay`, `KxMusicBubble`, `MusicPlaybackService` (jalan di luar jendela aplikasi/latar; Android 11+ memblokir tampilan toast kustom dari latar).
- Beda dengan index: tanpa animasi masuk/geser dan tanpa getar saat galat; merah ditentukan dari kata kunci, bukan flag `err`. Belum dikompilasi/diuji perangkat.

## Tahap 18c: logo klub kartu ringkasan, popup, dropdown (Master League tidak disentuh)
- `KxCornerLogo.java` (baru): logo klub samar di pojok kanan atas, dipotong mengikuti sudut kartu dan memudar ke kiri (padanan `mask-image` index).
- Kartu ringkasan (`GameScreens.home`): logo lebar 66%, geser keluar 9% kanan / 6% atas, opasitas .30, hanya saat VIP aktif (index: hanya Pro). Latar kartu kini gradasi radial `--ac2` 55% dari pojok kanan atas + garis aksen 28% (sebelumnya gradasi vertikal).
- Popup/dropdown (`KxDialog`): latar pekat, bingkai aksen, logo klub aktif lebar 58%, geser 9% kanan / 12% atas, opasitas .26, memudar ke kiri, hanya VIP (sebelumnya selalu tampil, 120dp, tanpa pudar). Baris daftar pilihan: padding 13/20, tinggi minimal 52, tekan = aksen 14% (index `.selrow`).
- Belum: judul grup lengket di daftar pilihan (`.selgrp`), toast dengan logo, dialog di `MainActivity` yang tidak lewat `KxDialog` (belum dihitung). Belum dikompilasi/diuji perangkat; periksa ukuran logo di dialog sempit dan performa saveLayer.

## Tahap 18b: Ringkasan dengan save disamakan dengan index (Master League tidak disentuh)
- `GameScreens.home()`: ditambah kartu "Tindakan cepat" (Dana klub dan Saldo pelatih dengan tombol tambah, lalu Pulihkan semua pemain, Naikkan kemampuan semua, Set CA/PA semua, Perpanjang semua kontrak, Ubah umur semua) tepat di bawah kartu ringkasan, dan kartu "Catatan" di bagian bawah. Aksi memakai `host.career().quickAction` dan aturan VIP yang sama dengan Editor > Aksi cepat. Label tombol uang memakai "+€1.000M"/"+€10.000M" (label index "+€1 M" salah satuan).
- Belum: "Ganti klub" (kartu clubHTML di index): native belum punya mesin pindah klub, jadi tidak dibuat. Splash gaya index dan kartu "Save di folder" menyusul.
- Belum dikompilasi/diuji perangkat.

## Croscek layar depan (tanpa save) terhadap source-reference/index.html
- Disamakan (GameScreens.welcome): kotak "Buka file save" memakai latar --card, sudut 20, padding 28/20/20; ikon folder 64dp sudut 20 (latar --inp2, garis --ac2, emoji 30); jarak judul/petunjuk 12/6/16; tombol "Pilih file" lebar minimal 150dp; catatan privasi berbentuk pil penuh (--ok 12% / garis 30%).
- Tidak bisa sama persis: bingkai gradasi (ac -> ok -> ac) di web; Android tidak mendukung garis bergradasi, jadi dipakai garis aksen satu warna.
- Sengaja BEDA (fitur native yang tidak ada di index, tidak dihapus): tombol "Karier baru", petunjuk Mode Offline/.Xsave, 6 kartu fitur (index 4: Pemain, Keuangan, Pelatih, Sejarah; native menambah Match dan Online), Cara pakai 4 langkah (index 3), teks privasi menyebut Online.
- Belum ada di native: kartu "Save di folder" (folderSaves) dan splash gaya index (ikon + "Your Football Save, Your Control." + bilah muat + foto stadion); native memakai intro KeeyX.Corp (KxSplash).
- Ringkasan dengan save (home/Ikhtisar) vs vHome index: native belum punya kartu klub (clubHTML), "Tindakan cepat" (Dana klub +1M/+10M, Saldo pelatih +1M, Pulihkan semua, Naikkan kemampuan, Set CA/PA, Perpanjang kontrak, Ubah umur), dan kartu Catatan di halaman itu; fungsi serupa ada di Editor > Aksi cepat. Native menambah kartu Match, notifikasi, hasil terakhir, Menu lainnya.

---

# KeeyX Native — Checkpoint 18 Desember 2026 (tahap 17: Papan statistik bergaya referensi)

## Status verifikasi (baca dulu)
- Perubahan tahap 15, 16, dan 17 BELUM dikompilasi Gradle dan BELUM diuji perangkat (tidak ada Android SDK). Jalankan PR validation (tes + assembleDebug) sebelum membangun APK.
- Koreksi catatan lama: jar JUnit ADA di lingkungan kerja (`/opt/gradle-8.14.3/lib/junit-4.13.2.jar` + `hamcrest-core-1.3.jar`). `StatBarsTest` dan `EuropePhaseTest` dijalankan dengan `org.junit.runner.JUnitCore`: 7 tes lulus. Tes tahap 16 lain yang murni (`SquadDepthTest`, `MlInboxTest`, `TrainingPresetsTest`) belum dijalankan ulang dengan JUnit asli; yang bergantung pada `Lang`/Android butuh stub.
- `KxMlPages` dikompilasi dengan `javac -sourcepath`: tidak ada simbol proyek yang gagal di baris yang diubah; sisa error hanya kelas Android/`org.json` (tanpa SDK). Itu bukan bukti kompilasi bersih.

## Perubahan tahap 17 (source)
- **Papan statistik**: tiga kolom (Top skor, Assist terbanyak, Rating) kini berbaris seperti screenshot referensi: nomor urut, logo klub, foto pemain, nama (dipotong), bilah warna (kuning gol, biru assist, hijau rating), dan nilai di kanan. Baris klub sendiri tetap disorot.
- `StatBars.java` (baru, logika murni): rasio bilah. Gol/assist = nilai / nilai tertinggi; rating = (rating - 5.0) / (tertinggi - 5.0). Bilah minimum 6% agar nilai kecil tetap terlihat. Dasar 5.0 adalah rancangan KeeyX, bukan rumus game.
- `KxMlPages.statRow/cardOf`: foto lewat `PlayerPhotoView.setCard(id)`. Kunci `c<kartu>`, `n<id>`, `p<id>` dipakai sebagai id kartu; untuk pemain dunia kecocokan id pemain = id kartu belum diverifikasi, jadi bila file foto tidak ada, tampil huruf/siluet bawaan. Logo klub tidak ditampilkan bila `team` kosong (0).
- Tes: `StatBarsTest` (4 tes, lulus lewat JUnitCore). `cardOf` hanya dicoba lewat harness manual, belum ada tes JUnit.
- Belum dicek di perangkat: lebar kolom di layar sempit (tiga kolom berdampingan), ukuran bilah/foto, performa 45 `PlayerPhotoView`.

- **Bagan babak gugur Eropa**: pengalih Kartu | Bagan di bawah babak gugur. Bagan = kolom per babak (Play-off, 16 besar, Perempat final, Semifinal, Final) yang digeser mendatar; tiap pertemuan dua baris (logo, nama, agregat). Pemenang tebal, yang kalah diredupkan, hanya bila save menyimpan `winner`; tanpa itu netral. Klub sendiri disorot. Bukan bagan bercabang bergaris: screenshot referensi tidak memuat bagan, jadi tata letak ini rancangan KeeyX. `KoBracket.java`, `KoBracketTest` (2 tes lulus via JUnitCore), `KxMlPages.bracket/bracketTie`. Belum dicek di perangkat (lebar kolom 190dp, geser mendatar di dalam scroll vertikal).

- **Pencetak gol laga Eropa (klub sendiri)**: save (`iml_europe_v1`, `matches[].scorers` dan `ko.*[].legs[].scorers`) hanya mencatat pencetak gol KLUB SENDIRI pada laga yang dimainkan/disimulasikan pengguna (`src` = sim/play): `{name, assist, ref, aref}`, tanpa menit dan tanpa sisi. Laga CPU dan gol lawan tidak tercatat, jadi tidak ditampilkan dan tidak ditebak. Dicek pada save contoh (musim 7): di 12 laga klub sendiri, jumlah entri `scorers` = gol klub sendiri pada skor.
  - Tampil di bawah laga klub sendiri pada panel Matchday dan pada leg babak gugur (tampilan Kartu): satu baris per pencetak ("Nama ×2 · assist: A, B"). Bila jumlah tidak cocok dengan skor, ada catatan ketidakcocokan.
  - Kode: `SeasonData.Match.goals` + `parseGoals`, `GoalSummary.java`, `KxMlPages.goalLines`. Tes: `GoalSummaryTest` (4 tes lulus via JUnitCore). `parseGoals` belum dijalankan di Java (tidak ada jar org.json di sini); logikanya dicek lewat skrip terhadap save asli.
  - Pada laga `play` kolom `ref`/`aref` kadang kosong tetapi nama tetap ada; yang dipakai hanya nama dan assist.

- **Detail pemain transfer (satu halaman, tiga panel)**: `KxMlTransferDetail` menggantikan laporan scout lama (`scoutReport`, ±110 baris dihapus dari `KxMasterLeague`; `scoutView` kini memanggil kelas baru; satu-satunya pemanggil: tombol "Laporan scout" di `KxMlTransfer`). Panel 1: foto bulat, nama, chip posisi + klub, Usia / Kontrak s/d / OVR. Panel 2: Laporan scouting (bintang Kemampuan saat ini + label, bintang Potensi + label, peta lapangan dengan posisi terdaftar disorot). Panel 3: Liga musim ini (Gol/Assist/Laga dari `iml_player_ratings`, kunci `n<id>`, scope liga sendiri) dan Nilai & transfer (nilai pasar, gaji/minggu, tombol Ajukan tawaran / Rekrut gratis / Jual lewat callback lama).
  - Sengaja tidak ditampilkan karena tidak ada di data pemain dunia: Kaki dominan, Tinggi/berat, Jenis kartu, posisi alami/bisa dimainkan, "Peran", dan "Harga permintaan" terpisah (save hanya punya `value`). Peta posisi hanya menyorot posisi terdaftar; ada keterangan di layar.
  - Logika murni: `ScoutText.java` (`ScoutTextTest`, 4 tes lulus via JUnitCore); `SeasonData.aggregatePlayer/playerSeason` + tes di `SeasonRatingTest` (BELUM dijalankan: tidak ada jar org.json di sini). Padanan skrip pada save asli menghasilkan angka masuk akal (mis. Raúl García 12 laga, 8 gol, 2 assist musim 7).
  - `KxMlPlayer.FIELD/FIELD_XY` kini package-private agar peta lapangan dipakai bersama. Tombol "Unduh wajah" lama (KxFaces) tidak ada di layar baru; foto lewat `PlayerPhotoView` seperti layar lain.
  - Belum dicek di perangkat: proporsi tiga kolom (1.0 : 1.7 : 1.15), tinggi kolom, tombol Kembali (memakai `act.refresh()` seperti detail pemain skuad).

## Masih belum
- Kompilasi Gradle, tes JUnit penuh, dan uji perangkat untuk tahap 15-17.
- Ikon rel kompetisi Eropa; pencetak gol LAWAN/laga CPU di Eropa (tidak ada di save).
- Taktik: tidak ada screenshot referensi (layar native `tacticsScreen` sudah ada; taktik disimpan di preferensi aplikasi lewat `TacticsStore`, bukan di save), jadi tidak dirapikan tanpa referensi. "Delegasikan satu musim penuh" (arti `plan.auto` belum diketahui).
- Skor babak tambahan/penalti Eropa tetap apa adanya (urutan angka belum terverifikasi).

---

# KeeyX Native — Checkpoint 18 Desember 2026 (lanjutan: Kedalaman, Kotak masuk, Rencana, Eropa)

## Status verifikasi (baca dulu)
- Semua perubahan tahap 15 dan 16 BELUM dikompilasi dan BELUM diuji perangkat: tidak ada Gradle/Android SDK. Jalankan PR validation (tes + assembleDebug) sebelum membangun APK.
- Yang dijalankan di lingkungan kerja: kelas logika murni (`SquadDepth`, `MlInbox`, `TrainingPresets`, `EuropePhase`) dikompilasi lewat modul `jdk.compiler` dengan stub `Lang` di luar repo, dan dicoba dengan harness manual yang meniru isi tesnya (semua lulus). Itu BUKAN tes JUnit (tidak ada jar JUnit). Seluruh source utama dipindai untuk error sintaksis (tidak ada); kompilasi penuh tidak mungkin tanpa android.jar.

## Perubahan tahap 16 (source)
- **Perbaikan kompilasi**: `KxMasterLeague.squad()` punya 10 baris kode setelah `return p;` (error "unreachable statement" menurut aturan Java). Dihapus.
- **Kedalaman (Skuad)**: pengalih Skuad | Kedalaman di halaman Skuad (di referensi ada di bilah atas; screenshot tidak menunjukkan isi layarnya, jadi tata letak adalah rancangan KeeyX). Per posisi: pemain alami dulu, lalu yang bisa dimainkan, diurut OVR, tanpa penalti posisi (rumus game tidak diketahui). Bingkai merah bila < 2 pemain alami. `SquadDepth.java`, `SquadDepthTest`, `KxMasterLeague.squadModeBar/depthView`.
- **Kotak masuk** (grup Beranda): daftar tugas DITURUNKAN dari save (starter cedera, slot starter kosong, starter lelah >= 50, kontrak habis musim ini, tawaran menunggu, cadangan cedera). Save tidak punya data inbox asli. Tombol hanya membuka tab terkait (tidak ada mesin saran rotasi). "Tawaran menunggu" = bid dengan `state` kosong; di save contoh tidak ada yang kosong, jadi belum teruji dengan data nyata. `MlInbox.java`, `KxMlInbox.java`, `MlInboxTest`, hook baru `Actions.openTab`.
- **Rencana mingguan**: tiga preset (Persiapan seimbang, Rotasi pemulihan, Fokus pengembangan) dengan label "Saran" (heuristik KeeyX dari jumlah pemain lelah/cedera), tombol Pakai dan "Pulihkan yang terakhir" (memakai `plan.prev_days`). Isi preset rancangan KeeyX, bukan data game; hari intens ditulis `"high"`. Tidak dibuat: "Delegasikan satu musim penuh" (arti `plan.auto` belum diketahui). `TrainingPresets.java`, `TrainingPresetsTest`.
- **Bug nilai hari**: save asli memakai `"high"` untuk hari intens (contoh: normal, high, high, normal, recovery), tetapi `KxTraining.load/next` dan `dayLabel/dayColor` hanya mengenal `intense`/`hard`, jadi hari "high" terbaca Libur dan muatan pekan terhitung rendah. Alias `high` ditambahkan. Catatan: mengetuk hari untuk berganti masih menulis `"intense"` (perilaku lama); belum diverifikasi apakah game menerima nilai itu.
- **Eropa**: penanda zona di tabel fase liga (1-8 langsung, 9-24 play-off, sisanya tersingkir; hanya untuk format 36 tim, selain itu tanpa zona) dan panel Matchday dengan pemilih 1..N, hasil laga, klub sendiri disorot, matchday awal = terakhir yang dimainkan. `EuropePhase.java`, `EuropePhaseTest`, `KxMlPages.matchdayPanel`. Belum: bagan (bracket) visual babak gugur (babak gugur tetap ditampilkan sebagai kartu per babak, tahap 15), daftar pencetak gol per laga seperti referensi (data tidak diperiksa), ikon rel kompetisi.
- **Layar masuk Master League**: ternyata SUDAH ada dan terpasang (`KxMlEntry`: Menu, Game baru, Simpanan dengan 5 slot, otomatis, cadangan, Simpan di sini/Timpa/Muat/Ekspor/Impor/Hapus). Baris audit tahap 15 yang menyebutnya belum ada keliru. Kesesuaian visual dengan screenshot belum dinilai di perangkat.

## Masih belum
- Kompilasi, tes JUnit, dan uji perangkat untuk semua item di atas dan tahap 15.
- Bagan bracket Eropa visual, pencetak gol per laga Eropa, bilah warna rating dan logo klub per baris di Papan statistik.
- Skor babak tambahan/penalti Eropa tetap ditampilkan apa adanya (urutan angka belum terverifikasi).

---

# KeeyX Native — Checkpoint 18 Desember 2026 (lanjutan: Rating di Papan statistik)

## Kolom Rating di Papan statistik (source, belum dikompilasi, belum diuji perangkat)
- Perbandingan dengan screenshot `ml.zip`: Papan statistik referensi punya tiga kolom (Top skor, Assist terbanyak, Rating). Native baru punya dua; kolom Rating ditambahkan.
- Sumber: tabel `iml_player_ratings` (kolom 0 scope `komp:tim`, 1 musim, 3 tim pemain, 4 kunci pemain, 6 rating, 7 menit). Rata-rata per pemain untuk musim berjalan dan liga sendiri, menit > 0, minimal 5 laga, 15 teratas. Kunci `c<kartu>` = pemain sendiri (nama dari skuad), `n<id>` = pemain dunia (nama dari `SeasonData.playerName`); kunci jenis lain (`w...`) dilewati, tidak ditebak.
- Kode: `NativeCareerRepository.ratingRows()`, `SeasonData.aggregateRatings/ratingLeaders/Rated`, `KxMlPages.ratings()`. Tes: `SeasonRatingTest`. Belum dijalankan (tidak ada Gradle/SDK).
- Perhitungan pada save contoh (skrip, bukan tes Java) menghasilkan 828 pemain bermain di liga 119 musim 7; nilai teratas sekitar 7.4.
- Perbedaan dengan referensi yang belum ditangani: bilah warna rating dan logo klub per baris.
- Hasil audit sisa beda dengan screenshot: Kotak masuk (Beranda), Kedalaman/Depth (Skuad), pilihan Rencana minggu, tampilan Eropa penuh (bagan babak gugur, pemilih matchday), layar masuk Master League (Game baru, Simpanan).

---

# KeeyX Native — Checkpoint 18 Desember 2026 (lanjutan: Berita)

## Layar Berita Master League (source, belum dikompilasi, belum diuji perangkat)
- `KxMlNews.java`; tab baru "Berita" di grup Beranda (`GameShell.ML_GROUPS`: Beranda, Berita, Dewan direksi) dan `KxMasterLeague.MENU/page`.
- Sumber (hanya baca): `iml_calendar_v1.log` (keuangan bulanan, bursa transfer, tawaran disepakati/ditolak/gagal, pemain memilih klub lain, hari akademi) dan hasil klub sendiri di Eropa dari data terstruktur (`iml_europe_v1`, memakai `SeasonData.europeMatches/europeKnockout`). Terbaru di atas, filter Semua/Transfer/Keuangan/Eropa/Lainnya, maks 80 baris.
- Teks log di save berbahasa Mandarin diterjemahkan lewat pola. Semua 18 baris non-penanda di save contoh cocok dengan pola (dicek dengan skrip terhadap save asli, bukan dengan tes Java).
- Nama klub Mandarin pada log tawaran tidak diterjemahkan dari kamus (save tidak punya pemetaan): baris dicocokkan ke `iml_market_v1.bids` (agreed: tanggal `agreed_on` + biaya; rejected: `reply_date` + nama pemain), lalu nama asli diambil dari ID klub lewat `SeasonData.clubName`. Pada save contoh keempat klub (Fulham, CA Osasuna, Preston North End, Millwall) ter-resolve (dicek dengan skrip, bukan tes Java). Bila tidak ada kecocokan pasti, nama klub dihilangkan, tidak ditebak.
- Keterbatasan: "Transfer gagal" dan "memilih klub lain" tidak memuat klub Mandarin, jadi tidak terpengaruh. Jenis log yang tidak dikenal tidak ditebak: dilewati dan jumlahnya ditampilkan di layar. Penanda "bulan mulai" dan log Eropa teks dilewati (Eropa diganti data terstruktur).
- Tes: `KxMlNewsTest` (terjemahan tiap jenis, jenis tak dikenal). Belum dijalankan: tidak ada Gradle/SDK di lingkungan ini.

---

# KeeyX Native — Checkpoint 18 Desember 2026 (lanjutan: babak gugur Eropa)

## Fase gugur Liga Champions / Liga Europa (source, belum dikompilasi, belum diuji perangkat)
- Tab Eropa (`KxMlPages.europe`) sebelumnya hanya menampilkan klasemen fase liga. Kini ditambah kartu per babak dari `iml_europe_v1.cur.comps.<kompetisi>.ko`: Play-off, 16 besar, Perempat final, Semifinal, Final (babak kosong dilewati).
- Tiap pertemuan menampilkan agregat, skor tiap leg + tanggal, babak tambahan/penalti bila ada, dan tim yang lolos; pertemuan klub sendiri disorot. Kartu juara/runner-up muncul bila `champion`/`runner_up` terisi (di save contoh masih kosong: musim 7 berhenti di semifinal, leg belum dimainkan).
- Model baru: `SeasonData.Tie`, `europeKnockout`, `europeChampion`, `europeRunnerUp`, `koStageName`.
- Skor `et` (babak tambahan) dan `pens` ditampilkan apa adanya; orientasi pasangan angkanya (tim a dulu atau tim kandang leg kedua dulu) belum terverifikasi, jadi tidak ditafsirkan.
- Tes: `KxMlEuropeKnockoutTest` (agregat, leg belum main, et/penalti, nama babak). Belum dijalankan: tidak ada Gradle/SDK di lingkungan ini.
- Masih belum: Kotak masuk, Depth, pilihan Rencana minggu. Draf fantasi dikeluarkan dari rencana (keputusan pengguna, 18 Des 2026); tidak ada kodenya di source. Pendahulu: lihat checkpoint di bawah.

---

# KeeyX Native — Checkpoint 18 Desember 2026 (lanjutan: tema khusus VIP)

## Transfer: Tawaran dan Pemain liga (source, belum dikompilasi, belum diuji perangkat)
- `KxMlTransferMore.java`; tab ditambahkan di `KxMasterLeague.TR_TABS` (Pasar, Scouting, Tawaran, Daftar jual, Pemain liga, Pemain bebas, Riwayat).
- **Tawaran**: riwayat bid saya dari `iml_market_v1.bids` (status, alasan, biaya, gaji/tahun/peran bila diterima) + ringkasan. Tawaran masuk (`offers`) kosong di save contoh; bila terisi, layar hanya menampilkan jumlahnya (struktur field belum diketahui, tidak ditebak).
- **Pemain liga**: pemain klub liga lain dari `iml_world_lg_*`, hanya untuk dilihat (filter posisi, cari, urut OVR/Nilai, maks 100 baris). Pembelian tetap lewat Pasar karena `commitTransfer` hanya bekerja di `iml_world_v1` (liga sendiri).
- Sebagian bid merujuk pemain yang tidak lagi ada di dunia yang dimuat; namanya tampil `Pemain #id`.
- Tes: `KxMlTransferMoreTest`. Belum dijalankan.

## Layar Master League baru dari data save (source, belum dikompilasi, belum diuji perangkat)
- `KxMlMe.java`: **Dewan direksi** (evaluasi musim dari `iml_coach_v1.employment.reviews` + kontrak) dan **Taruhan** (riwayat + ringkasan dari `bets`/`bet_stats`). Hanya membaca save. Memasang taruhan baru belum ada.
- Menu: grup Beranda = Beranda, Dewan direksi; grup Me = Pelatih, Dompet, Taruhan, Kursus, Editor (`GameShell.ML_GROUPS`, `KxMasterLeague.page/MENU`).
- Nama trofi bahasa Mandarin di save dipetakan ke Indonesia (`KxMlMe.trophies`); tes `KxMlMeTest`.
- Save hanya menyimpan 60 taruhan terakhir dari total `bet_stats.count`; layar menampilkan keterangannya.
- Koreksi audit: rel aktif ada di `GameShell.ML_GROUPS`; `KxMasterLeague.SECTIONS` bukan menu yang dipakai. Dompet/Kursus/Editor sudah terjangkau.
- Belum: Kotak masuk, Berita, Tawaran, Pemain liga, fase liga Eropa, Depth, Rating di Papan statistik, pilihan Rencana minggu.

## Ganti tema = khusus VIP (source, belum dikompilasi, belum diuji perangkat)
- Fitur baru `NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION`; teks di `VipStatus.describe`.
- Non-VIP: tema otomatis mengikuti warna klub. `MainActivity.pickedColor()` mengembalikan kosong dan `KxTheme.apply()` mengabaikan override bila VIP tidak aktif. Pilihan lama tidak dihapus; aktif lagi saat VIP kembali.
- Gate `VipStatus.require(...)` dipasang di: pilih warna klub, Ubah warna bebas, Simpan/Pakai preset, Reset, Perbaiki warna teks (`GameScreens`), serta layar tema lama (`MainActivity.showThemeScreen`).
- Hook `Host.reapplyTheme()` dipanggil setelah kode VIP diaktifkan/dihapus agar palet langsung berubah.
- Tes: `NativeVipAccessPolicyTest.themeCustomizationIsVipOnly`. Belum dijalankan (tidak ada Gradle/SDK di lingkungan ini); jalankan lewat PR validation.
- Status lainnya (Skuad 30/24, CI #15, dsb.) tidak berubah dari checkpoint di bawah.

---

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

### Klasemen ML (source, belum dikompilasi)
- Tab Klasemen: kolom Performa M/S/K, penanda zona, panel Jadwalku.
- Tab Liga: pemilih divisi (teratas/kedua), klasemen, hasil per pekan dengan tombol sebelum/berikut, pencetak gol/assist (hanya liga klub sendiri; data liga lain tidak ada di save). Belum dikompilasi.

### Sinkron skill dengan save game (source, belum dikompilasi)
- Save game (1.703 kartu) memakai 74 kunci skill. 15 kunci belum punya nama di GameData (sinkron PESDB sebelumnya membuang hellTrick, chipShotControl, crossOverTurn, noLookPass, scotchMove). Sudah ditambahkan.
- Alias soleControl, longRangeCurler, earlyCrosser tidak pernah muncul di save game; kini dikanonikkan ke stepOnSkillControl, longRangeDrive, earlyCross saat tulis dan tampil. Tes: SkillVocabularyTest (belum dijalankan).
- Belum disentuh: flag skill di parameters indeks 64-143 dan additional_skill_id (pemetaan sebagian masih dugaan).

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


## Update 18 Des 2026 — Layar ML Pemain & Kontrak (native)
- `KxMlPages.players()`: tab Daftar/Cedera, filter GK/DF/MF/FW, urut Rating/Usia/Posisi/Gaji/Habis/Kelelahan, foto pemain lewat `PlayerPhotoView` (jalur foto PESDB yang sama dengan skuad), kolom No./Posisi/Pemain/Rating/Level/Main/Gol/Assist/Status, tombol Jual (alur transfer yang sudah ada).
- `KxMlPages.contracts()`: ringkasan kontrak habis + total gaji/batas gaji, urut, kolom Gaji/Nilai pasar/Peran/Habis, tombol Sesuaikan (dialog kontrak lama via `Actions.editContract`).
- `KxMasterLeague.page()` kini memakai dua layar ini, tidak lagi mendelegasikan ke tabel lama.
- Status: source tersedia, terhubung ke UI. BELUM dikompilasi, BELUM diuji unit, BELUM diuji perangkat.
- Belum dikerjakan: detail pemain, Ikhtisar klub, Penghargaan, Transfer/Perkembangan/Keuangan/Musim versi tata letak screenshot.

## Update 18 Des 2026 — Password .Xsave dihapus
- Ekspor `.Xsave` kini gzip biasa tanpa kata sandi (`SaveFileCodec.write(doc, out)`); dialog password ekspor dan "Ganti Password" diganti ekspor langsung.
- Impor menerima file tanpa enkripsi; file lama yang terenkripsi (KXSV2) tetap meminta password agar masih bisa dibuka.
- Tes baru `exportWithoutPasswordRoundTrips`. Status: source berubah, BELUM dikompilasi/diuji perangkat.

## Update 18 Des 2026 — Detail pemain ML (native)
- `KxMlPlayer` (baru): detail pemain dengan tab Ikhtisar / Rating / Posisi / Skill / Gaya dan tombol Kembali, mengikuti screenshot ML.
- Ikhtisar: profil, radar enam atribut, kondisi (cedera/kebugaran), musim ini, kontrak. Rating: radar + bar atribut per kelompok. Posisi: peta lapangan (terdaftar/alami/bisa dimainkan dari parameter kecocokan posisi 1–13). Skill: daftar skill. Gaya: gaya menyerang/bertahan.
- Musim ini / Rating terbaru dibaca dari tabel save `iml_player_ratings` (rating, menit, gol, assist, pemain terbaik per laga; bila musim berjalan belum ada laga, dipakai musim terakhir yang punya data). Kondisi "Form" dari meta `iml_form_v1` (bukan moral; moral tidak ada di save). Kecocokan posisi dicek dengan save nyata: 2=alami, 1=bisa dimainkan. Gaya AI tidak ada di save.
- Ketuk baris di daftar Pemain kini membuka detail ini; tombol Edit pemain ada di bawah detail.
- Status: source tersedia, terhubung ke UI; BELUM dikompilasi, BELUM diuji perangkat.


## Update 18 Des 2026 — Nama pemain bawaan
- `assets/player_names.tsv`: 4.093 pasangan ID kartu -> nama, diambil dari save ML (.imlsave musim 7, .Xsave musim 9) dan save eFootball 73. `PlayerNames` memuatnya; `NativeCareerRepository.resolvedName()` memakainya sebagai cadangan terakhir (setelah nama di save/data dunia), sehingga tidak lagi muncul "KeeyX #id" untuk pemain yang ada di daftar.
- Tes JVM `PlayerNamesTest` lulus (parser + isi asset). Status: source tersedia, terhubung ke UI; BELUM dikompilasi Gradle, BELUM diuji perangkat.
- Sekitar 1.150 ID di save eFootball 73 masih tanpa nama (butuh data PESDB).


## Update 18 Des 2026 — Ikhtisar klub ML (native)
- `KxMlClub` (baru): tab Klub di Master League kini memakai layar Ikhtisar klub native (kartu klub + form 5 laga + pelatih + gelar liga, peringkat/poin/gol/kebobolan/kekuatan/komposisi skuad, Hasil terbaru, Selanjutnya, keuangan ringkas, pencetak gol klub), tidak lagi memanggil `act.delegate("club","Ikhtisar")`. Hanya membaca save.
- Tidak ada di save: tahun berdiri, stadion, moral/kebugaran dewan, dan target dewan; bagian itu sengaja tidak ditampilkan.
- Status: source tersedia, terhubung ke UI; syntax diperiksa, BELUM dikompilasi Gradle, BELUM diuji perangkat.
- Belum dirapikan: Penghargaan, Taktik, Pelatih, Laporan, Transfer/Perkembangan.


## Update 18 Des 2026 — Penghargaan ML (native)
- `KxMlHonors` (baru): tab Penghargaan di Master League kini native bergaya screenshot: Ruang trofi (rak 5 jenis trofi dari `iml_honors_v1`), baris ringkasan Karier, Tren posisi liga (memakai `GameScreens.TrendView`, kini package-private), dan tombol "Musim-musim lalu" yang membuka daftar per musim. Hanya membaca save.
- Tidak ada di save: trofi piala/kontinental selain Juara Liga, Top Skor, Empat Besar, UCL, UEL; jadi rak hanya menampilkan 5 jenis itu.
- Status: source tersedia, terhubung ke UI; syntax diperiksa, BELUM dikompilasi Gradle, BELUM diuji perangkat.
- Belum dirapikan: Taktik, Pelatih, Laporan, Transfer/Perkembangan.


## Update 18 Des 2026 — Pelatih & Dompet ML (native)
- `KxMlCoach` (baru): tab Pelatih (kartu pelatih + Keseluruhan, Dompet pribadi, gaji kontrak/minggu, gajian berikutnya, bar Kemampuan batas 90, tombol Edit pelatih) dan tab Dompet (saldo, gaji kontrak, total gaji, diselesaikan sampai, riwayat transaksi 60 terbaru) bergaya screenshot ML. Hanya membaca `iml_coach_v1`.
- `Actions` mendapat `editCoach()` dan `editWallet()` supaya Edit pelatih dan Ubah saldo tetap bisa dipakai; implementasi di `GameScreens`.
- Gajian berikutnya dihitung = `paid_through` + 7 hari (sesuai pola screenshot). Teks bonus per kemampuan di screenshot tidak ditampilkan karena rumusnya tidak ada di save.
- Status: source tersedia, terhubung ke UI; syntax diperiksa dengan javac (tanpa Android SDK), BELUM dikompilasi Gradle, BELUM diuji perangkat.
- Belum dirapikan: Taktik, Laporan, Transfer/Perkembangan.


## Update 18 Des 2026 — Laporan pertandingan ML (native)
- `KxMlReport` (baru): segmen "Laporan" di Jadwal (Hasil / Kalender / Laporan). Daftar pekan yang sudah dimainkan, header skor + hasil (M/S/K), penanda ringkas, sorotan (pemain terbaik, pencetak gol/assist), dan tabel rating pemain kedua tim (starter lalu cadangan). Hanya membaca `iml_player_ratings`.
- Penanda "Clean sheet / Menang telak (selisih 3+) / Pesta gol (6+ gol)" diturunkan dari skor, bukan dari data statistik laga.
- Tidak ada di save sebagai data terbaca: penguasaan bola, tembakan, xG, umpan kunci, penyelamatan (telemetri laga tersimpan terkompresi, formatnya belum didekode), jadi bagian "Statistik laga" di screenshot sengaja tidak ditampilkan.
- Rating hanya ditampilkan bila skor pada baris rating tim sendiri sama dengan skor laga (pengaman bila penomoran fixture tidak cocok); musim berjalan yang belum ada laga menampilkan "belum ada pertandingan".
- Status: source tersedia, terhubung ke UI; syntax diperiksa dengan javac (tanpa Android SDK), BELUM dikompilasi Gradle, BELUM diuji perangkat.
- Belum dirapikan: Taktik, Transfer/Perkembangan.


## Update 18 Des 2026 — Transfer ML (native)
- `KxMlTransfer` (baru): daftar pemain transfer bergaya screenshot — tabel Posisi / Pemain (foto) / Klub / Usia / Rating (bintang) / Potensi (bintang) / Harga; di lanskap ada panel "Detail pemain" di kanan (rating, potensi, harga klub, gaji diharapkan, tombol Ajukan tawaran/Rekrut gratis/Jual dan Laporan scout). Di potret ketuk baris tetap membuka laporan scout seperti sebelumnya.
- Dipakai oleh tab Pasar, Scouting, Daftar jual, dan Pemain bebas; filter, pencarian dan urutan di Pasar tidak berubah. Alur beli/jual memakai callback lama (`act.buy` / `act.sell`).
- Bintang potensi = OVR + (PA − CA) / 2 (rumus yang sama dengan laporan scout). Tidak ada di save/belum dibuat: status "Tidak dijual", tombol Pantau dan Bandingkan, tab Tawaran dan Pemain liga dari screenshot.
- Status: source tersedia, terhubung ke UI; syntax diperiksa dengan javac (tanpa Android SDK), BELUM dikompilasi Gradle, BELUM diuji perangkat.
- Belum dirapikan: Taktik, Perkembangan (Rencana mingguan, Latihan individu, Catatan, Akademi), detail pemain transfer versi screenshot.


## Update 18 Des 2026 — Hapus aset HTML tak terpakai
- `app/src/main/assets/kx_glb_viewer.html` dihapus: tidak ada referensi di kode Java, manifest, build.gradle, tes, maupun workflow. Satu-satunya WebView yang tersisa adalah pemutar YouTube di `KxMusicOverlay`.


## Update 18 Des 2026 — Latihan individu ML (native)
- `KxMlDev` (baru): tab Perkembangan → Latihan individu kini berupa tabel bergaya screenshot ML: Posisi / Pemain (foto) / Usia / Rating / Potensi / Target / Akumulasi periode ini / Musim ini. Di potret kolom Usia, Potensi, Akumulasi dan Musim ini disembunyikan agar muat (usia dan potensi dipindah ke baris nama).
- Data hanya dibaca dari `iml_training_v1` (target, poin) dan `iml_growth_v1` (kenaikan latihan musim terakhir). Ketuk baris tetap membuka dialog pilih atribut lama (`KxMasterLeague.pickTraining`, kini package-private).
- Potensi = OVR + (PA − CA) / 2 (rumus sama dengan scout/transfer). "Fase" diturunkan dari usia dan CA/PA; teks alasan dari screenshot (menit bermain, "sedang diamati", skill terbaru) tidak ditampilkan karena tidak ada di save. Batas slot "0 / 5" di screenshot juga tidak ditiru: save tidak membatasi jumlah pemain berlatih.
- Status: source tersedia, terhubung ke UI; sintaks diperiksa dengan javac (tanpa Android SDK), BELUM dikompilasi Gradle, BELUM diuji perangkat. `individual()` lama di `KxMasterLeague` tidak lagi dipanggil.
- Belum dirapikan: Taktik, Rencana mingguan, Catatan perkembangan, Akademi, detail pemain transfer.


## Update 18 Des 2026 — Master League dikunci lanskap
- `GameShell.open()` kini memanggil `enforceOrientation()`: section `ml` (semua tab ML, termasuk menu ML) meminta `SCREEN_ORIENTATION_SENSOR_LANDSCAPE`; section lain kembali memakai preferensi orientasi tersimpan (`applySavedOrientation`). Preferensi tersimpan tidak diubah oleh ML.
- Tombol putar disembunyikan di header ML, dan `toggleOrientation()` tidak berbuat apa-apa saat di ML.
- Status: source berubah, sintaks diperiksa javac, BELUM dikompilasi Gradle, BELUM diuji perangkat. Perlu dicek di perangkat: transisi Home(potret) ↔ ML, dan kembali dari ML ke Home.


## Update 18 Des 2026 — Kode potret Master League dihapus
- Semua cabang potret dihapus dari `KxMasterLeague`, `KxMlClub/Coach/Entry/Fans/Honors/Pages/Player/Report/Transfer/Dev` (ternary `land ? A : B` → A, `if (land)/else` → cabang lanskap). Parameter dan field `land` dihapus dari konstruktor dan pemanggil (`GameScreens`).
- `KxMasterLeague.bottomBar()` (navigasi bawah potret) dihapus; header ML di `GameShell.mlTopBar()` kini hanya versi lanskap (tanpa crest kecil, tab potret, tombol putar).
- Bagian `GameShell` untuk section lain tetap punya mode potret.
- Koreksi catatan: sebelum update ini `javac` tidak terpasang di lingkungan kerja, sehingga pemeriksaan "sintaks javac" pada KxMlDev dan kunci lanskap sebenarnya belum berjalan. Kini diperiksa dengan `java -m jdk.compiler` pada 13 file terkait: tidak ada error struktural baru dibanding source asli (sisa 2 error "valueOf ambiguous" juga ada di source asli, akibat tidak adanya Android SDK).
- Status: source berubah, BELUM dikompilasi Gradle, BELUM diuji perangkat.
- Sisa kosmetik: indentasi blok yang dilipat belum dirapikan; `KxMasterLeague.chrome()` lama tidak punya pemanggil; `individual()` lama di `KxMasterLeague` tidak terpakai.


## Update 18 Des 2026 — Pembersihan kode mati ML
- Source ML dilipat ulang dari versi sebelum penghapusan potret, kini dengan indentasi blok yang sudah dirapikan.
- Dihapus dari `KxMasterLeague`: `chrome()`, `bottomBar()`, `topBar()`, `sideRail()`, `statusChip()`, `individual()` lama, serta metode privat tanpa pemanggil: `statSurface`, `glassOn`, `marketRow`, `pillMenu`, `sideMenu`, `menuTile`, `openTab`, `detail(int)` (≈280 baris).
- Verifikasi: kompilasi `jdk.compiler` pada file terkait tidak menambah error struktural, dan tidak ada simbol tak terselesaikan baru dibanding source asli (selain yang berasal dari ketiadaan Android SDK).
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.


## Update 18 Des 2026 — Catatan perkembangan & Akademi ML (native)
- `KxMlDev.notes()`: Catatan perkembangan berupa tabel bergaya screenshot (chip posisi, foto + nama, "Musim S · Pekan P", chip kenaikan atribut/potensi hijau-merah di kanan, header "N item"). Ketuk baris membuka detail pemain. Sumber: `iml_growth_v1.events` (maks 80 grup terbaru). Tanggal kalender (mis. 12/4) tidak ditampilkan karena tidak ada di event.
- `KxMlDev.academy()`: Akademi dua panel — kiri ringkasan (lambang klub, Angkatan terbaru / Bergabung / Total lulusan, tanggal angkatan), kanan kartu pemain akademi 2 kolom (foto, posisi, status Bergabung/Dilepas, asal klub, Rating → Potensi, bar progres). Sumber: `iml_youth_v1`.
- Tidak ditampilkan karena tidak ada di data: usia pemain akademi, skill, "+N musim ini", "Hari akademi berikutnya", tombol Pratinjau pengungkapan, dan teks aturan akademi dari screenshot. Rating hanya muncul bila pemain sudah ada di skuad.
- Dihapus: `growthNotes()` dan `academy()` lama di `KxMasterLeague`.
- Verifikasi: kompilasi `jdk.compiler` dengan sourcepath proyek — semua referensi ke kelas/anggota proyek dari `KxMlDev` terselesaikan; sisa error hanya kelas Android (tanpa SDK).
- Status: source tersedia, terhubung ke UI; BELUM dikompilasi Gradle, BELUM diuji perangkat.
- Belum dirapikan: Taktik, Rencana mingguan, detail pemain transfer.


## Update 18 Des 2026 — Overlay musik: header playlist, baris, putaran piringan
- Dihapus dari header Playlist: tombol toggle video dan tombol YouTube (`vidTog`, `ytBtn`). Daftar playlist kini hanya judul + jumlah lagu.
- Baris playlist: judul satu baris dengan elipsis, tinggi minimum 36 dp; tinggi daftar potret 228 dp (tepat 6 baris, tidak terpotong).
- Piringan (`KxMusicOverlay.Disc` dan `KxMusicBubble.Disc`): putaran kini digerakkan per frame (`postOnAnimation`, 2,4 dtk/putaran), tidak lagi memakai `ObjectAnimator`, jadi tidak mati saat skala animasi sistem/hemat daya = 0. `setPlaying` memanggil `syncSpin()` tiap refresh agar putaran pulih bila view baru terpasang.
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.

## Update 18 Des 2026 — Volume tidak naik sendiri saat lagu ganti
- Penyebab: `MusicPlaybackService` memakai fade-in 2,2 dtk (gain 0 → penuh) tiap lagu mulai, plus fade-out 2,5 dtk di akhir lagu, sehingga volume terdengar merayap naik.
- Perbaikan: `startFade()` kini hanya memastikan gain penuh dan tidak menjalankan `fadeTick`; `startIfReady()` memakai gain 1. Volume mengikuti slider (dan ducking fokus audio) langsung.
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.

## Update 18 Des 2026 — Fade-out akhir lagu dikembalikan
- Fade-in tetap dihapus (lagu baru langsung volume slider). Fade-out 2,5 dtk di akhir lagu aktif lagi lewat `fadeTick` (hanya untuk lagu lebih dari 6,5 dtk). `startFade()` kini memulai `fadeTick` dengan gain awal penuh.
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.

## Update 18 Des 2026 — Tombol musik luar aplikasi ikut ukuran & bagian terlihat
- `KxMusicBubble` kini membaca `size` (60–160%) dan `show` (30–100%) dari pref `kx_mu_pos` (sama dengan Pengaturan › Tombol musik di dalam aplikasi). Setelah digeser, piringan menempel ke tepi kiri/kanan terdekat dan menyelip keluar sebesar (100 − show)%. Pada 100% tetap terlihat penuh dengan jarak 4 dp.
- Perubahan slider berlaku saat piringan luar dimunculkan lagi (saat keluar dari aplikasi). Tombol volume melayang (`VolumeService`) sudah punya slider Ukuran dan Bagian yang terlihat sendiri.
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.

## Update 18 Des 2026 — Tombol bisu di panel musik (1/4 penyamaan dengan index)
- Ikon speaker di samping slider volume kini tombol: ketuk = bisu/bunyi, ikon jadi `volmute` merah (0xFF8A8A) saat bisu. Ikon baru `volmute` di `KxIconView`.
- `MusicPlaybackService`: field `muted` (pref `muted` di PREF), aksi `MUTE`, `isMuted()/setMuted()`; `applyPlayerVolume()` memakai gain 0 saat bisu. Nilai slider volume tidak berubah; menggeser slider membatalkan bisu (seperti index).
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.

## Update 18 Des 2026 — Hapus per lagu di playlist (2/4 penyamaan dengan index)
- Tiap baris playlist di `KxMusicOverlay.songRow` punya tombol ✕ (30 dp). Ketuk = hapus dari playlist saja, file di HP tidak dihapus, tanpa dialog (seperti index).
- `MusicPlaybackService`: aksi `REMOVE` + `removeAt(ctx, idx)`. Hapus lagu sebelum yang diputar → indeks digeser; hapus lagu yang diputar → lanjut ke lagu pengganti di posisi sama (putar/jeda dipertahankan); hapus lagu terakhir → playlist kosong dan layanan berhenti.
- Tinggi daftar potret jadi 240 dp (6 baris × 38 dp + jarak).
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.

## Update 18 Des 2026 — Play pertama macet lalu force close
- Dugaan penyebab (dari kode, belum direproduksi): saat layanan musik baru hidup, `restorePlaybackState()` (onCreate) lalu aksi `QUEUE` (play pertama) masing-masing memeriksa SETIAP lagu di thread utama dengan `getPersistedUriPermissions()` + `openFileDescriptor()` + query nama ke provider. Untuk ratusan lagu itu ratusan panggilan IPC dua kali → UI macet → ANR/force close. Play berikutnya cepat karena `jump()` memakai antrean yang sudah ada.
- Perbaikan: `persistedReadable()` mengambil daftar izin sekali per muat; `quickAccess()` hanya cek di memori (file hilang ditangani saat lagu dimuat); `knownNames()` memakai nama tersimpan (`queue_names`) sehingga tidak query ulang. Query nama hanya untuk lagu yang belum dikenal.
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat. Bila masih macet, ambil log crash (`CrashLog`) untuk penyebab pastinya.

## Update 18 Des 2026 — Putaran ikut refresh rate HP, notifikasi volume diminimalkan
- `KxFps.applyTo(Context, LayoutParams)` baru: menerapkan pilihan Frame rate (bawaan = refresh tertinggi layar) ke jendela overlay. Dipakai `KxMusicBubble` (piringan di luar aplikasi). Putaran piringan luar kini memakai `setRotation` (RenderThread, vsync) alih-alih menggambar ulang bitmap tiap frame; kecepatan berbasis waktu (2,4 dtk/putaran) sehingga sama di 60/90/120 Hz.
- `VolumeService`: kanal notifikasi baru `volume_min_v3` dengan IMPORTANCE_MIN (tanpa ikon bilah status, tanpa suara/pop-up, tersembunyi di layar kunci), `CATEGORY_SERVICE`, `FOREGROUND_SERVICE_DEFERRED`. Layanan tetap foreground sehingga tombol volume tetap aktif saat aplikasi ditutup. Notifikasi tidak bisa dihapus total (aturan Android untuk foreground service); `volume_hidden_v2` lama dibiarkan.
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat. Perlu dicek di HP (MIUI): ikon bilah status hilang, tombol volume tetap hidup setelah aplikasi disapu dari recent.

## Update 18 Des 2026 — Penanda lagu aktif "♪" (3/4 penyamaan dengan index)
- Baris playlist (`KxMusicOverlay.songRow/styleRow`) tanpa kolom nomor; lagu yang diputar diberi "♪ " di depan judul, warna aksen, tebal, latar aksen. Judul asli disimpan di tag TextView sehingga ganti lagu cukup mewarnai ulang 2 baris.
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.

## Update 18 Des 2026 — Animasi buka panel musik (4/4 penyamaan dengan index)
- `KxMusicOverlay.animateOpen`: panel turun dari atas sambil muncul (0,6 dtk, kurva .2/.8/.2/1 seperti `mpDown`); judul, tiap bagian atas, dan playlist naik 12 dp + membesar dari 97% bergantian (jeda 0,12 dtk, +0,05 dtk per bagian, 0,45 dtk, seperti `mpIn`); 5 baris lagu pertama masuk dari kiri berurutan (`mpInL`) setelah daftar dibangun.
- Bagian yang disembunyikan saat dibuka (kotak video/YouTube) tidak dianimasikan. Bila skala animasi sistem = 0, animasi langsung selesai dan panel tetap tampil.
- Status: BELUM dikompilasi Gradle, BELUM diuji perangkat.


## Update 18 Des 2026 — Gain musik dibuat konstan saat transisi
- Menghapus seluruh fade otomatis per track dari MusicPlaybackService: tidak ada fade-in saat mulai dan tidak ada fade-out 2,5 detik menjelang lagu selesai.
- Gain sekarang hanya ditentukan slider volume, mute, dan ducking Audio Focus; diterapkan sebelum MediaPlayer.start(). Jeda otomatis 2 detik antar-lagu tetap ada.
- Ini mengatasi pola volume turun menjelang akhir lalu kembali penuh pada track berikutnya yang dapat terdengar seperti lonjakan. Belum dikompilasi Gradle atau diuji pada speaker/headset/Bluetooth.


## Update 18 Des 2026 — Pemuatan musik ditunda sampai diperlukan
- MusicNow memisahkan pemuatan metadata/sampul dari pencarian lirik. Metadata dan sampul hanya dimuat saat musik berjalan atau panel terlihat; lirik hanya dimuat saat panel musik terbuka.
- Saat aplikasi dibuka dengan musik berhenti dan panel tertutup, tidak ada ekstraksi metadata, decode sampul, maupun permintaan lirik jaringan otomatis.
- Status: source diubah dan dicatat; BELUM dikompilasi Gradle, BELUM diuji perangkat.


## Update 18 Des 2026 — Penghematan render kaset dan cache logo
- KxCassetteView memakai ulang Path/RectF saat render, mengurangi alokasi per frame; spokes reel memakai rotasi Canvas dan titik unit tetap.
- NowPlayingPanel memanggil MusicNow dengan status panel terlihat agar metadata/lirik dapat dimuat ketika panel ini aktif; teks status tidak di-set ulang bila tidak berubah.
- ClubCrests.fetch membaca dan menyimpan cache memori, menggabungkan fetch paralel untuk ID klub sama, dan menahan percobaan ulang logo yang gagal selama masa cache miss. Invalidation override kini menghapus cache small dan large.
- Status: source berubah di main; BELUM dikompilasi Gradle dan BELUM diuji perangkat.

---

## 21 Desember 2026 — Status konsolidasi KeeyX-Update

Catatan status lengkap dan daftar pekerjaan lanjutan: `docs/native-migration/NATIVE_MIGRATION_STATUS.md`, bagian **21 Dec 2026 — KeeyX-Update consolidation checkpoint**.

- Target kerja tetap `KeeyX-Update`; `main` tidak diubah.
- UI lama sementara dipertahankan hanya untuk kebutuhan audit. Rombak total UI ditunda sampai migrasi fitur dan validasi stabil.
- All Rank dan GM ledger mendapat perubahan backend; tes/build CI belum terkonfirmasi berhasil.
- Audit seluruh branch dan folder `baseline/legacy-hybrid` masih berjalan. Belum ada branch yang dihapus.
- Format save wajib mengikuti kontrak ketat `.Xsave`; mengganti ekstensi `.imlsave` tidak boleh membuat file diterima.


- 21 Des 2026: Memperbaiki batas pemeriksaan handler pada tes All Rank (`ab41fd1`). Audit GM mengonfirmasi biaya masuk liga 25 juta GM/musim; biaya pertandingan 10 juta dan hadiah hasil berlaku untuk matchmaking ad-hoc All Rank, bukan fixture liga terjadwal. Tes/CI dan clean install database masih harus diverifikasi.


- Koreksi aturan GM (21 Des 2026): hadiah seri All Rank ditetapkan 7.500.000 GM; angka 10.000.000 GM pada catatan sebelumnya tidak berlaku.


## 21 Desember 2026 — All Rank reward tiers
- All Rank memakai satu antrean untuk semua pilihan tingkat 10–100 juta GM; pemain dapat dipasangkan lintas tingkat.
- Hadiah per pemain mengikuti tingkat yang dipilih sendiri: menang 1,5× (15–150 juta), seri 0,75× (7,5–75 juta), kalah 0.
- Tingkat hadiah bukan taruhan yang dipotong dari saldo. Biaya matchmaking tetap 10 juta GM per pemain seperti aturan backend sebelumnya; ini terpisah dari tingkat hadiah.
- Data tingkat disimpan per sisi pertandingan agar tidak berubah ketika profil/antrean diperbarui.
- Implementasi ada di migrasi 039 dan tes unit. CI/database clean install belum diverifikasi.


## 21 Desember 2026 — Sambungan tier hadiah AllRank native
- `NativeOnlineApiClient.joinAllRank` punya overload dengan parameter `long rewardTierGm`, memvalidasi 10–100 juta GM per kelipatan 10 juta, lalu mengirim `reward_tier_gm` ke backend.
- Overload lama tetap memakai 10 juta GM sebagai tier default, sehingga pemanggil lama tidak rusak.
- Biaya matchmaking tetap 10 juta GM; tier bukan stake/potongan saldo. Backend tetap satu antrean lintas-tier dan menghitung hadiah tiap pemain dari tier miliknya.
- Belum dihubungkan ke selector UI karena UI akan dirombak total. BELUM dikompilasi Gradle / diuji perangkat; jangan anggap integrasi build sudah lolos.


## 21 Desember 2026 — Perketat validator Cloud Sync .Xsave
- Backend cloud hanya menerima GZIP password-free berisi envelope `keeyx-career-save` schema 1 dan `career.sourceSave` dengan format `73ml-save` valid.
- GZIP legacy tanpa envelope dan envelope schema selain 1 ditolak. Ditambahkan tes regresi untuk kedua kasus.
- Berlaku untuk Cloud Sync karier offline saja; data Online Match, AllRank, dan Online League tetap bersumber dari server, bukan .Xsave.
- Port dilakukan selektif dari branch strict-import, bukan merge branch divergen. Tes/build belum dijalankan.


## 21 Desember 2026 — Strict reader di jalur eksternal
- Import dari pemilih file dan restore Cloud Sync dialihkan ke `SaveFileCodec.readXsave()` yang hanya menerima GZIP password-free dengan envelope KeeyX schema 1.
- Autosave, backup/slot internal dan pembuatan karier baru tetap memakai `read()` sebagai parser internal; jalur tersebut tidak dipaksa menjadi format eksternal.
- Ditambahkan tes strict reader: envelope valid diterima; JSON legacy, GZIP legacy, dan format password lama ditolak. Build/tes belum dijalankan atau diverifikasi.


## 21 Desember 2026 — Hasil audit jalur ekspor/autosave
- Ekspor resmi `.Xsave` memakai writer password-free dan envelope KeeyX; Cloud Upload memakai serialisasi envelope yang sama. Cloud Restore dan import eksternal telah diarahkan ke strict reader.
- Autosave privat disimpan melalui `NativeAutosaveCodec` dan dipulihkan lewat parser internal; jalur ini memang berbeda dari file ekspor.
- Ekspor sukses menandai dokumen tersimpan dan membersihkan autosave. Kegagalan ekspor tidak menjalankan langkah sukses.
- Backup karier otomatis masih perlu inspeksi implementasi `backup()/restoreBackup()`; belum ada perubahan atau klaim verifikasi pada bagian itu.
- Build/tes belum dijalankan.


## 21 Desember 2026 — Restore backup karier
- Backup karier otomatis menyimpan GZIP envelope KeeyX di direktori privat aplikasi (maksimal tiga file) dan juga mencoba memperbarui slot `KxMlEntry.AUTO`.
- Restore file backup GZIP kini memakai strict `readXsave()`, sesuai format yang dibuat oleh `toGzipBytes()`. Slot AUTO tetap merupakan jalur berbeda dan belum diubah.
- Belum ada verifikasi build/tes.


## 21 Desember 2026 — Slot Master League
- Slot bernomor serta AUTO/PRE ditulis sebagai GZIP envelope KeeyX melalui `toGzipBytes()`; pemuatan slot kini memvalidasi dengan `readXsave()`.
- Autosave sesi perangkat tetap memakai format terenkripsi Keystore tersendiri, tidak dicampur dengan slot maupun file ekspor.
- Build/tes belum diverifikasi.


## 21 Desember 2026 — Kompatibilitas slot legacy
- Slot privat dibaca strict terlebih dahulu. Fallback hanya mengizinkan payload bare `73ml-save` yang berhasil divalidasi; setelah itu slot dinormalisasi ke envelope KeeyX.
- Envelope KeeyX yang malformed tidak dapat memakai fallback legacy. File eksternal tetap strict tanpa fallback. Batas baca slot 70 MiB.
- Build/tes belum dijalankan.


## 21 Desember 2026 — Ketahanan tulis slot
- KxMlEntry.writeSlot() sekarang memakai temp-file + flush/fsync + rename untuk file payload dan metadata; file lama tidak ditruncate sebelum file baru lengkap.
- Payload utama dipasang sebelum metadata ringkasan; metadata adalah cache dan bukan bagian dari transaksi data utama.
- Build/tes dan uji perangkat Android belum dijalankan. File.renameTo() perlu diuji pada perangkat target.


## 21 Desember 2026 — Backup dan slot metadata recovery
- Backup privat kini ditulis atomik; restore melewati backup terbaru yang rusak dan mencoba kandidat valid berikutnya menggunakan strict .Xsave reader.
- Backup AUTO yang gagal tidak lagi disembunyikan. Rotasi backup hanya menghitung .json.gz, tidak menghitung temp file.
- Slot dengan payload tetapi metadata rusak tetap ditampilkan sebagai data tersimpan (bukan slot kosong), dan pembacaan metadata dibatasi 16 KiB.
- Ringkasan metadata belum dibuat ulang otomatis dari payload. Build/tes dan uji perangkat belum diverifikasi.


## 21 Desember 2026 — Ketahanan pemulihan autosave
- Restore autosave mencoba file terenkripsi terbaru terlebih dahulu; jika rusak/Keystore tidak tersedia, fallback mencoba file legacy session.json.gz tanpa menghapus sumber.
- Dokumen hasil restore legacy ditandai dirty dan tetap harus diekspor menjadi .Xsave portabel. Autosave baru akan ditulis pada siklus autosave berikutnya.
- Autosave worker menggunakan temp file, fsync, generation guard, dan pemindahan ke target di bawah lock. Interval 45 detik dan onStop snapshot asynchronous berarti perubahan setelah snapshot terakhir masih berisiko hilang bila proses dihentikan sebelum worker selesai.
- Belum dilakukan uji force-stop, power-loss, reset Keystore, build, atau tes perangkat.


## 21 Desember 2026 — Autosave responsif terhadap perubahan
- markDirty() sekarang memberi notifikasi ke MainActivity; dokumen aktif menjadwalkan snapshot setelah debounce 1,5 detik. Polling 45 detik dan onStop tetap dipertahankan sebagai lapisan tambahan.
- Jika perubahan baru datang ketika worker sibuk, atau I/O gagal, snapshot dicoba ulang otomatis. Listener dokumen lama dilepas saat dokumen aktif diganti.
- Cakupan tetap bergantung pada disiplin semua mutasi memanggil markDirty(); jalur mutasi langsung yang tidak menandai perubahan masih perlu audit. Build/tes dan uji force-stop belum dilakukan.


## 21 Desember 2026 — Audit trigger perubahan autosave
- Autosave sekarang terpicu debounce 1,5 detik dari markDirty(), dengan polling 45 detik sebagai fallback. Worker menjadwalkan ulang jika ada perubahan selama penulisan atau jika I/O gagal.
- Jalur mutasi utama NativeCareerRepository dan NativeSaveRepository menggunakan SaveIntegrity.mark() yang memanggil markDirty(); transaksi langsung di GameScreens dan restore backup juga menandai dokumen dirty.
- Pengaturan tema, musik, taktik, dan file mod adalah state terpisah, bukan data karier yang perlu masuk ke .Xsave. Tetap perlu audit jika ada jalur mutasi JSON langsung baru yang tidak melalui repository.
- Build/tes dan uji force-stop belum dilakukan.


## 21 Desember 2026 — Race ekspor vs autosave
- Ekspor mengambil snapshot JSON dan changeCount di main thread; worker hanya menulis SaveDocument hasil parse snapshot, bukan dokumen aktif.
- Autosave lokal hanya dihapus setelah ekspor sukses dan hanya jika dokumen aktif belum berubah sejak snapshot diambil. Jika berubah, autosave dipertahankan dan dijadwalkan ulang. Ekspor gagal tidak mengubah status autosave.
- Atomicity file tujuan ekspor bergantung pada DocumentProvider; belum ada uji concurrent edit/export atau build perangkat.


## 21 Desember 2026 — Race autosave saat ganti karier
- Pergantian dokumen aktif membatalkan generasi snapshot lama, menghapus autosave sesi sebelumnya dan menyiapkan autosave dokumen baru jika dirty.
- Worker lama tidak dapat commit snapshot setelah generasinya dibatalkan. Setelah worker selesai, sesi baru yang dirty dijadwalkan untuk autosave.
- Belum diuji melalui build atau uji perangkat/concurrency.


## 21 Desember 2026 — Checkpoint audit pemulihan autosave
- Jalur penulisan: temp file → flush/fsync → move ke `session.Xsave`; pemulihan tidak membaca `session.tmp`.
- Jika proses mati sebelum move selesai, file utama lama tetap menjadi kandidat pemulihan. Timestamp punya fallback ke `lastModified()` jika preferensi belum sempat diperbarui.
- Batas yang tersisa: autosave dari `onStop()` asynchronous dan dapat terhenti oleh force-stop/process kill sebelum worker selesai. Perubahan setelah snapshot terakhir belum dijamin tersimpan.
- Build dan pengujian perangkat belum dilakukan.


## 21 Desember 2026 — Checkpoint atomic autosave replacement
- Snapshot baru tidak langsung menggantikan satu-satunya file lama: `session.previous` menjadi fallback selama proses replacement.
- Saat startup/penawaran restore, target yang hilang dipulihkan dari `session.previous`; target valid yang sudah ada diprioritaskan.
- Batas tetap: force-stop sebelum snapshot selesai ditulis masih dapat kehilangan perubahan terbaru. Belum ada build/uji perangkat.


## 21 Desember 2026 — Checkpoint validasi backup autosave
- `session.previous` tidak dipulihkan hanya berdasarkan keberadaan file; harus lolos autentikasi/dekompresi/parser `.Xsave` di worker.
- Target valid menang; bila target invalid dan backup valid, backup dipulihkan. Backup invalid tidak dipromosikan.
- Validasi berjalan di worker agar tidak memblokir UI. Build dan uji perangkat belum diverifikasi.

## Autosave recovery audit — KeeyX-Update
- Commit `92ea03278e9f634770872683f0aa0c555c760b9d`: decryption now uses an existing Android Keystore key only. A missing alias is reported as unavailable; read/validation no longer generates a replacement key.
- This preserves encrypted autosave bytes when the device key is missing or invalidated. It does not recover data whose original key has been permanently lost.
- Static review: target and `session.previous` are authenticated/decompressed and parsed as strict KeeyX `.Xsave` before selection. Invalid target + valid backup promotes backup; valid target wins over backup; legacy `session.json.gz` remains a fallback during restore.
- Remaining risk: restore itself still performs file decrypt/parse synchronously on the UI thread. Runtime crash-point, corrupt-file, and Keystore-invalidated tests have not been executed.
- GitHub Actions push runs for commit `92ea032`: none returned. Android build, unit tests, and device tests: NOT VERIFIED. `main` unchanged.

## Autosave restore thread-safety follow-up
- Commit `78f325f603ac45896cc57b422710c4b775c574c9`: encrypted autosave decrypt, GZIP decode, strict `.Xsave` parse, and legacy fallback file read now run on the single autosave worker rather than the Android UI thread.
- A non-cancelable progress dialog is shown while recovery runs; the resulting SaveDocument is attached to the Activity only on the UI thread after worker completion.
- Candidate reads are synchronized with autosave file replacement via `autosaveFileLock`.
- Static review only. Android build, unit tests, corrupt-file fixtures, process-kill swap tests, and real Keystore invalidation tests remain NOT VERIFIED. `main` unchanged.

## Autosave recovery policy tests
- Added `AutosaveRecoveryPolicy` and JVM tests covering: both valid (target wins), target invalid/missing with valid previous (previous selected), both invalid/missing (none selected), and valid target with invalid previous (target wins).
- Integrated the tested selection policy into `MainActivity.offerAutosaveRestore()`.
- Commits: `47d94651c8f5d894c59d9538cabe0ac76956f22f` (policy), `6997bc8376493bf0391eff87655af361616261cc` (tests), `9d0ffaf08b385a1a101d66d561eb64e9337ada0b` (integration).
- Tests have been authored but NOT executed. They do not simulate Android Keystore invalidation or process termination between filesystem moves; those still require instrumentation/device testing.
- `main` remains unchanged.


## Autosave cleanup completeness
- Commit `22e51ac262ac3fcde83d07bfac3882646df95346`: explicit autosave discard (`Buang`) and document-switch invalidation now remove all session candidates: `session.Xsave`, legacy `session.json.gz`, `session.tmp`, `session.previous`, and `session.invalid`.
- Deletion runs under `autosaveFileLock` after incrementing the autosave generation, so an older in-flight snapshot cannot later install itself over the cleared session.
- This is a static code change only. Build, JVM tests, file-operation fault injection, force-stop tests, and Android Keystore tests remain NOT VERIFIED. `main` unchanged.


## Autosave replacement transaction hardening
- Added `AutosaveFileTransaction`: validates the temporary encrypted `.Xsave` before moving candidates; validates the current target and backup before deciding which file may be rotated; a corrupt target can no longer overwrite a valid `session.previous`.
- The previous candidate is retained until the new target has been installed and authenticated/decompressed/parsed successfully. Failed installation attempts restore a previously validated backup when possible; stale cleanup is best-effort.
- Snapshot generation is captured before the JSON snapshot is read, binding the worker to the generation active when snapshotting began. A later Buang/document switch invalidates that snapshot.
- Added JVM fault-injection tests for failed moves, simulated process death after each replacement move, corrupt target + valid backup, and invalid temporary snapshots.
- Commits: `9ec16a6` (transaction helper), `f5e21e1` (fault-injection tests), `6607191` (MainActivity integration).
- Tests are authored but NOT EXECUTED. Android Gradle build, runtime force-stop/power-loss, and device/Keystore tests remain NOT VERIFIED. `main` unchanged.


## Durable Buang tombstone / anti-resurrection
- Audit found that cleanup ignored `File.delete()` return values. If storage refused deletion, stale autosave candidates could still be offered on the next launch.
- Added `AutosaveDiscardMarker` (`session.discarded`): write + flush + `FileDescriptor.sync()` happens BEFORE deleting any session candidate. Startup recovery and the final restore-prompt gate both suppress all candidates while the marker exists.
- Explicit Buang and document-switch invalidation now leave candidate files untouched if the tombstone cannot be persisted. This favors safe suppression over accidental restoration.
- The tombstone is removed only after a newly written encrypted autosave has passed transaction validation. A failed tombstone removal keeps recovery suppressed rather than exposing stale data.
- Added JVM tests for tombstone persistence across a simulated restart, retained stale candidates, marker clearing, idempotent clearing, and marker-write failure.
- Commits: `22fa5d2` (marker helper), `f3fa8b4` (MainActivity gates), `754a126` (persistence-failure handling), `091a725` (tests).
- Tests and Gradle build are NOT EXECUTED / NOT VERIFIED. Runtime storage fault-injection and device restart tests remain required. `main` unchanged.

## 21 Desember 2026 — Audit force-stop, storage penuh, dan Keystore
- Commit `2f86340`: jalur `restoreAutosave()` kini memeriksa `session.discarded` sebelum mulai, di dalam `autosaveFileLock` sebelum membaca kandidat, dan sekali lagi di UI sebelum memasang dokumen hasil restore. Ini menutup race ketika restore sudah antre sementara Buang/pergantian dokumen lebih dulu membuat tombstone.
- Commit `9650bbb`: sebelum transaksi mengganti target, autosave memeriksa apakah target/backup lama ada tetapi keduanya tidak dapat diverifikasi. Jika tidak ada tombstone Buang, snapshot baru dibatalkan dan kandidat lama dipertahankan. Ini mencegah pembuatan kunci Keystore baru ketika alias lama hilang lalu penghapusan diam-diam atas ciphertext yang tak lagi dapat dibuka.
- Static review: penulisan terenkripsi dilakukan ke `session.tmp`, lalu `flush()` + `FileDescriptor.sync()`; kegagalan I/O sebelum transaksi hanya membersihkan temp. Transaksi mempertahankan target/backup tervalidasi sampai target baru lolos autentikasi GCM, dekompresi, dan parser strict `.Xsave`. Kegagalan Keystore saat membaca tidak membuat kunci pengganti.
- Batas force-stop: snapshot dibuat dari dokumen aktif di main thread, tetapi proses masih dapat dihentikan sebelum worker selesai menulis dan memasang temp. Debounce 1,5 detik + polling 45 detik + `onStop()` mengurangi jendela risiko, tetapi tidak menjamin perubahan terakhir tersimpan sebelum force-stop.
- Belum ada simulasi storage penuh, kill proses pada setiap crash point, Keystore key hilang/invalidated, build Gradle, eksekusi tes JVM, atau uji perangkat. Semua tetap NOT VERIFIED. `main` tidak diubah.

## 21 Desember 2026 — Pemisahan matchmaking Online dari save Offline
- Commit `8d8a54c`: panel Main Bersama/Online tidak lagi disembunyikan saat belum ada karier Offline. Tombol tanding lokal tetap hanya ditampilkan jika save Offline tersedia.
- Commit `e21c3f9`: matchmaking Simulasi dan Realtime tidak lagi memanggil `localTeam()`, `NativeCareerRepository`, `sd`, atau `.Xsave`. Alur mengambil musim aktif dari `myLeagues`, memuat 30 pemain melalui `leagueRoster`, meminta pilihan 11 pemain utama + 13 cadangan, lalu mengirim identitas pemain melalui `joinOfficial()`. Klien memvalidasi bahwa seluruh 24 pilihan unik dan berasal dari roster resmi musim tersebut.
- Commit `f424de1`: halaman taktik Match Online tidak lagi memanggil `TacticsStore.current(repo)`, `MatchDay`, `MatchDay.enginePlayer`, atau `repo.stampOnlineBases()`. Halaman itu hanya mengatur preferensi formasi/gaya main Online; informasi roster, susunan, dan kekuatan berasal dari server saat matchmaking. Efek manajer dan rencana pergantian berbasis pemain Offline hanya ditampilkan pada mode Karier.
- Tanding LAN lokal tetap menggunakan skuad karier Offline sebagai fitur lokal terpisah; itu bukan sumber roster untuk antrean server Online.
- Verifikasi statis setelah perubahan: pencarian pada `GameScreens.java` tidak menemukan lagi pemanggilan `api.join(token, ...)` atau `TacticsStore.current(a, repo, on)`; jalur matchmaking menggunakan `joinOfficial(token, ...)`. `repo.stampOnlineBases()` tersisa pada `localTeam()` untuk tanding LAN lokal saja.
- Belum menjalankan Gradle build, unit tests, atau pengujian backend/perangkat. Perubahan kode belum dinyatakan lulus build/runtime. `main` tidak diubah.
- Commit `f41411b`: penanganan error serialisasi preferensi taktik Online ditambahkan agar kegagalan JSON ditampilkan sebagai pesan, bukan lolos dari callback UI.

## 21 Desember 2026 — Audit lanjutan All Rank (selesai: pemeriksaan kontrak backend + API native)

### Aturan yang sudah dikonfirmasi dari source
- **Tingkat 10–100 juta GM adalah tier hadiah, bukan nominal taruhan/stake.** Tier dipilih per pemain dan tidak didebit dari saldo.
- Tier yang diterima: 10, 20, 30, ... 100 juta GM. Matchmaking memakai satu antrean All Rank; lawan boleh memilih tier berbeda. Query lawan tidak memfilter `reward_tier_gm`.
- **Biaya masuk pertandingan All Rank tetap 10 juta GM per pemain**, didebit server saat pasangan pertandingan dibuat. Kedua debit berada dalam transaksi database yang sama; bila salah satu debit gagal, transaksi dibatalkan.
- Hadiah dihitung dari tier masing-masing pemain: menang 1,5× tier; seri 0,75× tier; kalah 0. Untuk tier dasar 10 juta: menang 15 juta, seri 7,5 juta, kalah 0. Nilai seri mengikuti koreksi terakhir, bukan 10 juta.
- Tier kedua sisi disalin dari antrean ke `home_reward_tier_gm` dan `away_reward_tier_gm` pada record pertandingan agar tidak berubah bila profil/antrean berubah.
- Roster All Rank berasal dari profil resmi server; backend membangun ulang tim kanonis. Klien hanya mengirim identitas pemain, susunan harus 11 starter + 13 cadangan.
- All Rank tetap terpisah dari fixture Online League. Fixture liga terjadwal tidak memakai biaya matchmaking/hadiah All Rank.
- Hasil ad-hoc diproses setelah laporan kedua pemain cocok. Reward ditulis melalui GM ledger dalam transaksi hasil; idempotency key per akun/pertandingan mencegah pembayaran ganda.
- Backend membatasi rematch pasangan yang sama maksimal 3 dalam 24 jam dan memisahkan antrean berdasarkan mode/live, bukan berdasarkan tier hadiah.

### Source yang sudah diperiksa
- `backend/src/gm-ledger.mjs`: konstanta biaya, hadiah dasar, daftar tier, kalkulasi menang/seri/kalah, debit/credit ledger.
- `backend/src/server.js`: `onlineQueueJoin` (profil, canonical roster, antrean lintas-tier, penyimpanan tier, debit biaya) dan `onlineMatchResult` (laporan, verifikasi, reward).
- `backend/migrations/039_all_rank_reward_tiers.sql`: kolom tier pada antrean dan kedua sisi pertandingan, dibatasi CHECK ke nilai 10–100 juta.
- `backend/test/all-rank-standalone-profile.test.mjs`: tes source-level untuk antrean lintas-tier, tier per sisi, profil resmi dan pemisahan liga.
- `NativeOnlineApiClient.joinAllRank(..., rewardTierGm)`: validasi tier dan pengiriman `reward_tier_gm`.

### Status pekerjaan
- **Audit kontrak backend/API: selesai.** Tidak ditemukan ketidaksesuaian antara migrasi 039, kalkulasi GM ledger, handler antrean/hasil, dan payload API native pada bagian yang diperiksa.
- **Audit UI selesai:** pencarian pada `GameScreens.java` tidak menemukan teks All Rank maupun pemanggilan `joinAllRank()` / `saveAllRankProfile()`. API helper ada, tetapi belum ada layar/penghubung UI yang aktif.
- **Belum selesai:** selector tier di UI native belum dihubungkan; belum ada alur UI All Rank end-to-end yang terpasang.
- **Belum diverifikasi:** menjalankan backend test suite, migrasi PostgreSQL dari database kosong, CI, Gradle build Android, dan uji perangkat. Jangan klaim lulus sebelum hasil aktual tersedia.
- Target tetap `KeeyX-Update`; `main` tidak disentuh. Tidak ada branch yang dihapus.
- Jangan mengulang audit source di atas kecuali ada perubahan pada file/kontrak terkait. Lanjut berikutnya: audit integrasi UI All Rank dan panggilan API, lalu tambahkan selector tier ketika fase UI native dikerjakan.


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
- Commit `33d110c`: refined each home/away lineup heading with a clear side label, club name, player-count pill, and divider to improve scanability on mobile.
- This is presentation-only; player selection, match simulation, result reporting, and settlement logic are unchanged.
- Build, unit tests, and device layout verification for this commit are pending. `main` remains untouched.


## 21 Dec 2026 — Master League home responsive layout
- Commit `f206000`: Master League home now uses a two-column dashboard only in landscape; portrait phones stack the main match panel and secondary information vertically at full width.
- Fixes the narrow side-column layout on portrait screens without changing match, standings, or season data behavior.
- Build, JVM tests, and physical-device portrait/landscape verification are pending. `main` remains untouched.


## 21 Dec 2026 — Master League player portrait identity sync
- Commits `29bf078` and `596cd55`: bench-list portraits and the player-detail profile now set the explicit `_pesdb_card_id` before `setCard()` starts asynchronous photo loading, matching the existing squad-card order.
- This prevents the photo loader from starting without the provider identity; if no valid local/provider portrait exists, the existing safe avatar fallback remains.
- No player data, roster selection, or gameplay rules changed. Build, unit tests, and device verification are pending. `main` remains untouched.


## 21 Dec 2026 — Master League player detail responsive layout
- Commit `324c406`: player overview panels now use a horizontal weighted layout in landscape and full-width vertical stacking in portrait. This fixes the mismatch between the old implementation and its intended responsive behavior, where profile/radar/condition panels could become too narrow on phones.
- No player data or gameplay behavior changed. CI/device verification is pending; `main` remains untouched.


## 21 Dec 2026 — Player detail tabs responsive pass
- Commit `19dc3ed`: Rating attribute groups now stack as single full-width panels in portrait and remain two-column in landscape. Skill chips use a compact two-column grid on portrait phones and retain the wider five-column layout in landscape.
- Position tab uses the responsive panel helper from `324c406`; Style retains its two balanced cards. No player attributes, skills, or gameplay calculations changed.
- CI verification is pending; `main` remains untouched.


## 21 Dec 2026 — Master League squad portrait layout
- Commit `bfdf336`: added a dedicated portrait branch for the Skuad tab. Phones now show the formation pitch at full width, followed by squad strength/interaction guidance and a two-column substitute-card list. The landscape pitch-plus-reserve-table layout remains intact.
- Existing tap-to-swap, drag/drop, long-press player detail, and player-card identity setup are preserved. No roster or match rules changed.
- CI/device verification is pending; `main` remains untouched.


## 21 Dec 2026 — Global Chat foundation
- Added migration `041_global_chat.sql`: server-owned message storage, account block list, message reports, moderation mute state, bounded message length, and room-key constraints.
- Added `docs/phases/PHASE354_GLOBAL_CHAT_FOUNDATION.md` defining free access, privacy rules, staged delivery, and moderation requirements.
- This is a database foundation only. Authenticated API endpoints, verified public manager identity, native chat UI, and CI/database validation are not complete yet. Do not describe Global Chat as usable until those stages pass.
- Work remains on `KeeyX-Update`; `main` unchanged.


## 21 Desember 2026 — PHASE355 Dynamic Online League Scaling
- Menambahkan `docs/phases/PHASE355_DYNAMIC_ONLINE_LEAGUE_SCALING.md` pada commit `a893348e9f0062286ce50f03f916a8f59d441340`.
- Dokumen menetapkan rancangan grup dinamis, penempatan otomatis oleh server, keanggotaan stabil selama musim, promosi/degradasi saat pergantian musim, dan pemisahan beban Global Chat dari match workers.
- Target awal sekitar 20 klub per grup adalah parameter perencanaan, bukan batas tetap. Ambang pembuatan grup, aturan promosi/degradasi, dan kualifikasi Eropa wajib diaudit dari implementasi backend saat ini sebelum coding.
- **Belum diimplementasikan**: belum ada allocator, perubahan schema, fixture generator baru, feature flag, atau load test. Aturan musim 14 hari, jadwal 09.00/16.00/19.00 WIB, GM, All Rank, dan kompetisi Eropa tidak diubah.
- Berikutnya tetap UI dan penyelesaian fondasi Global Chat; audit dan implementasi scaling dilakukan setelahnya. `main` tidak disentuh.


## 21 Desember 2026 — Master League dashboard portrait density
- Commit `b437c58`: kartu statistik dashboard Master League kini memakai dua kolom pada potret dan tetap tiga kolom pada lanskap. Ini memberi ruang lebih lega untuk angka dan label di layar ponsel.
- Baris terakhir yang tidak penuh diberi spacer agar lebar kolom tetap seimbang.
- Perubahan hanya tata letak; nilai statistik, sumber data, dan aturan pertandingan tidak berubah.
- Belum diverifikasi melalui Gradle build, unit tests, atau perangkat fisik. `main` tidak disentuh.


## 21 Desember 2026 — Klasemen Master League responsif untuk potret
- Commit `b99041a`: pada potret, tabel klasemen mempertahankan lebar kolom yang dapat dibaca dan ditempatkan dalam scroll horizontal; panel Jadwalku ditumpuk di bawah tabel dengan lebar penuh.
- Lanskap tetap memakai tabel dan panel Jadwalku berdampingan. Data klasemen, zona, performa, dan jadwal tidak diubah.
- Belum diverifikasi melalui Gradle, unit tests, atau perangkat fisik. `main` tidak disentuh.


## 21 Desember 2026 — Hasil pertandingan Master League pada potret
- Commit `3481b2d`: daftar pekan pada tab Hasil kini memakai lebar halaman penuh di mode potret; scroll horizontal yang tidak diperlukan dihapus.
- Panel skor tetap berada di bawah daftar pekan pada potret. Mode lanskap tetap memakai daftar pekan dan panel skor berdampingan.
- Tidak mengubah hasil, fixture, pemilihan pekan, atau aturan kompetisi. Kalender 4 kolom dan panel detail kalender tidak diubah.
- Belum diverifikasi melalui Gradle build, unit tests, atau perangkat fisik. `main` tidak disentuh.


## 21 Desember 2026 — Laporan pertandingan responsif
- Commit `05085e0` dan `91c152a`: tab Jadwal > Laporan kini menumpuk daftar pekan dan detail laporan pada mode potret; mode lanskap tetap dua kolom.
- Tabel rating kedua tim juga ditumpuk vertikal pada potret agar nama dan rating pemain tidak terjepit; lanskap tetap berdampingan.
- Data laporan tetap read-only. Tidak menambahkan statistik yang tidak tersedia di save dan tidak mengubah ledger pertandingan.
- Belum diverifikasi melalui Gradle build, unit tests, atau perangkat fisik. `main` tidak disentuh.


## 21 Desember 2026 — Scroll laporan portrait
- Commit `00002eb`: konten detail laporan portrait kini memakai satu scroll halaman utama, tanpa ScrollView vertikal bersarang. Ini menghindari konflik gesture scroll saat laporan panjang.
- Lanskap tetap mempertahankan scroll terpisah untuk daftar pekan dan detail.
- Tidak ada perubahan pada parsing save, rating, skor, gol, atau assist. Belum diverifikasi melalui Gradle build, unit tests, atau perangkat fisik.


## 21 Desember 2026 — Validasi ledger laporan pertandingan
- Commit `e26d13f`: sebelum event gol/assist dari `my_league_state_v1.played[pekan]` dipakai, laporan kini mencocokkan fixture berdasarkan klub kandang/tandang dan skor dengan pertandingan terpilih.
- Jika fixture tidak cocok atau metadata tidak tersedia, event ledger dilewati; laporan tidak mengambil gol/assist dari pertandingan lain hanya karena nomor pekannya sama. Rating dan data save tidak ditulis/diubah.
- Build dan unit tests untuk commit ini menunggu hasil CI.


## 21 Desember 2026 — Validasi rating laporan
- Commit `be03390` dan kompatibilitas Android `6db58c8`: baris rating laporan kini ditolak jika ID pemain kosong, rating bukan angka valid/di luar skala 0–10, menit tidak valid/tidak positif, atau skor perspektif tim tidak cocok dengan fixture terpilih.
- Validasi skor diterapkan untuk kedua tim (tim sendiri dan lawan), bukan hanya tim sendiri. Data yang tidak lolos tidak ditampilkan sebagai rating pertandingan.
- Tidak mengubah save, tabel rating, maupun statistik sumber. Build/unit tests menunggu CI.


## 21 Desember 2026 — Pemilihan pekan laporan per musim
- Commit `c5ae5aa`: pilihan pekan laporan kini diikat ke ID klub, kompetisi, dan musim. Saat salah satu konteks berubah, laporan otomatis memilih pertandingan terbaru yang tersedia, bukan mempertahankan nomor pekan dari konteks lama.
- Jika belum ada pertandingan, pilihan lama direset. Pergantian pekan dalam musim/kompetisi/klub yang sama tetap mempertahankan pilihan pengguna selama pekan tersebut tersedia.
- Tidak mengubah save atau data pertandingan.


## 21 Desember 2026 — Identitas pemain pada laporan
- Commit `83a7e28`: lookup nama pemain tidak lagi membuang karakter pertama dari ID yang bukan prefiks dunia `n`/`w`. ID numerik mentah dipertahankan; ID kartu `c...` tetap memakai katalog pemain save.
- Jika nama dunia tidak ditemukan, laporan tetap menampilkan ID sebagai fallback `Pemain #...` dan tidak menebak identitas pemain.


## 21 Desember 2026 — Agregasi gol/assist pemain pada laporan
- Commit `cc5c134`: ledger `user_match` menyimpan satu entri per kejadian; laporan kini mengelompokkan kejadian berdasarkan ID kartu pemain dan menampilkan jumlah (mis. `×2`) agar beberapa gol/assist dari pemain yang sama tidak hilang akibat deduplikasi teks.
- Nama pemain tetap berasal dari katalog save/serial; fallback tetap berupa ID, tanpa menebak identitas.
- Tidak mengubah ledger atau save.

## 21 Desember 2026 — Catatan keputusan UI, mode permainan, VIP dan Non-VIP

### Prioritas pengerjaan
- Prioritas saat ini adalah audit dan perombakan UI native terlebih dahulu, dikerjakan bertahap per layar. Mesin/renderer game 3D dikerjakan setelah tahap UI selesai.
- Target UI: realistis, premium, terasa seperti game football management/console sports profesional; jangan terlihat seperti hasil desain AI generik.
- Gunakan panel solid dengan dasar hitam/navy, aksen warna yang tenang dan tidak mencolok, tipografi profesional, hierarki informasi jelas, jarak/spacing rapi, serta foto pemain/stadion yang natural dan relevan.
- Hindari transparansi global berlebihan, glow/neon berlebihan, gradient mencolok, kartu generik berulang, dan dekorasi foto yang tidak menyatu dengan layout.
- Layout wajib responsif untuk portrait dan landscape. Implementasi UI harus native Android Java; jangan memakai WebView/HTML/JavaScript/Capacitor sebagai UI.
- Pertahankan identitas klub dan logo klub pada tempat yang konsisten. Semua popup, dropdown, menu, dan kontrol harus mengikuti tema serta hak akses pengguna.
- Audit seluruh layar dan referensi legacy/index/video sebelum menyatakan desain selesai. Jangan menghapus fitur lama hanya demi menyederhanakan UI.

### Struktur tiga mode — wajib terpisah
1. **ML Offline**: karier lokal, klub, skuad, transfer, kontrak, trofi, keuangan karier/manajer, dan progres lokal. Format simpan utama adalah `.Xsave`.
2. **Liga Online**: kompetisi server-authoritative, klub/divisi/skuad resmi dari katalog server, jadwal, klasemen, hasil, promosi/degradasi, dan status musim. Data kompetisi online tidak disimpan sebagai progres karier lokal di `.Xsave`.
3. **All Rank Online**: ranking global, poin kompetitif, statistik dan riwayat peringkat yang bersumber dari server.
- Ketiga mode harus independen. Berpindah tab/mode tidak boleh menghapus, menimpa, atau mencampur progres mode lain.
- Keuangan karier offline, Wallet Online, dan statistik All Rank adalah domain data yang berbeda; jangan satukan saldo atau riwayatnya.
- Fitur Career Offers/negosiasi karier offline tidak boleh tercampur ke alur Liga Online.
- Liga Online memakai klub/skuad resmi dan aturan server. Pergantian identitas klub pada batas musim tidak boleh diam-diam menukar pemain atau menghapus statistik, kontrak, umur, atribut, maupun riwayat pemain.

### VIP dan Non-VIP — persyaratan wajib, jangan sampai terlupakan
- Kedua kelas pengguna harus tetap didukung pada seluruh UI dan fitur. Jangan menghapus Non-VIP, jangan membuat permainan inti menjadi demo, dan jangan memberi VIP keunggulan kompetitif yang merusak fairness.
- **Non-VIP**: tetap dapat mengakses permainan inti dan fitur kompetisi yang memang dibuka untuk semua pengguna; memakai tema standar/bawaan; tidak mendapat kustomisasi tema VIP.
- **VIP**: mendapat hak kustomisasi tema/preset dan benefit tambahan sesuai entitlement yang aktif. Hak akses harus mengikuti masa aktif VIP.
- **Musik Non-VIP**: musik otomatis sesuai aturan produk saat aplikasi dibuka; tidak menyediakan playlist, tombol tambah lagu, equalizer, kontrol volume, atau overlay musik VIP; musik berhenti saat aplikasi ditinggalkan. Jangan tampilkan kontrol VIP yang terkunci seolah-olah aktif.
- **Musik VIP**: playlist, tambah lagu, equalizer, volume, kontrol musik, overlay mengambang, serta pemutaran background di luar aplikasi sesuai entitlement VIP.
- UI harus membedakan dengan jelas fitur yang tersedia untuk Non-VIP, benefit VIP, dan fitur VIP yang terkunci. Berikan informasi status/masa aktif VIP secara jelas tanpa mengganggu alur utama.
- Status VIP, masa aktif, pembayaran, Wallet, dan hak akses harus diverifikasi oleh server; UI bukan sumber otoritas entitlement.
- VIP tidak boleh mengubah hasil pertandingan, rating pemain, matchmaking, atau fairness kompetisi secara tidak adil.

### Ketentuan penyimpanan dan integritas data
- `.Xsave` adalah format save karier portabel resmi. Mengganti ekstensi file legacy seperti `.imlsave` atau `73ml-save` menjadi `.Xsave` tidak menjadikannya file `.Xsave` yang valid.
- Backup, restore, import, export, dan cloud sync wajib memvalidasi envelope/struktur `.Xsave` yang sebenarnya.
- Autosave internal terenkripsi Android Keystore tetap dibedakan dari file portabel `.Xsave`.
- Mode read-only/format yang tidak dikenal atau schema lebih baru tidak boleh dapat dimutasi secara tidak sengaja.
- Jangan mengklaim build, unit test, atau uji perangkat berhasil sebelum ada hasil verifikasi yang nyata.

### Status dan batas perubahan
- Catatan keputusan ini menjadi acuan audit UI dan implementasi berikutnya.
- Pengerjaan repo tetap pada branch `KeeyX-Update`; `main` tidak boleh diubah/di-merge tanpa izin eksplisit.
- Tahap UI belum boleh dinyatakan selesai hanya berdasarkan catatan desain; tetap perlu audit kode, build, unit test, dan pemeriksaan portrait/landscape pada perangkat.

---

## 22 Desember 2026 — Audit statistik karier dan round-trip .Xsave

**Status pekerjaan: audit kode dan penambahan tes SELESAI; validasi CI masih berjalan. Jangan mengulang audit ini kecuali ada regresi atau perubahan terkait.**

- Cakupan audit: pencatatan statistik pemain setelah pertandingan, identitas pemain saat substitusi, transfer, rollover musim, arsip musim, serta ekspor/impor `.Xsave`.
- Hasil: statistik karier `games`, `goal`, dan `assist` tetap disimpan pada identitas kartu pemain; transfer tidak menimpa total karier; rollover musim mengarsipkan snapshot dan tidak mereset total karier. Jalur pertandingan normal memiliki penjagaan fixture sudah dimainkan dan callback penyelesaian satu-kali.
- Format portabel standar menggunakan GZIP `.Xsave` tanpa password; impor ketat `SaveFileCodec.readXsave()` hanya menerima envelope KeeyX yang valid. Mengganti ekstensi file legacy tidak membuatnya valid.
- Celah tes yang ditemukan sudah ditutup dengan `standardXsaveStrictImportPreservesCareerTotalsAndSeasonArchive`: tes mengekspor save melalui jalur standar lalu mengimpornya melalui `readXsave()`, dan memeriksa total karier, penanda umur, arsip musim, serta snapshot pemain historis.
- Commit tes: `1f774f790c7dcff0e01fe059a16dde50b8831f90` — `test: cover career stats in strict standard Xsave round trip`.
- CI Native #1413 / run `50970887990`: **masih berjalan saat checkpoint ini ditulis**. JVM unit tests sedang berjalan; compile debug APK dan cloud `.Xsave` backend validation masih menunggu. Jangan tandai validasi lulus sebelum run selesai.
- Potensi risiko yang dicatat, belum terbukti sebagai bug pada alur normal: `playNextRound()` tidak mengunci keseluruhan pemilihan dan penandaan fixture terhadap dua pemanggilan konkuren. Jangan mengubahnya tanpa reproduksi/test yang menunjukkan jalur konkuren memang dapat terjadi.
- Berikutnya: selesaikan/pastikan CI #1413. Setelah lulus, lanjutkan audit terpisah pada perilaku merge/conflict cloud sync untuk statistik karier; jangan mengulang audit pertandingan, transfer, rollover, atau round-trip `.Xsave` di atas.
- Branch kerja tetap `KeeyX-Update`; `main` tidak disentuh.

## 22 Desember 2026 — Audit konflik Cloud Sync untuk statistik karier

**Status: audit statis implementasi klien dan backend SELESAI; tidak ada perubahan kode produksi. Validasi CI untuk HEAD dokumentasi masih berjalan.**

- Cloud Sync menyimpan satu snapshot utuh `.Xsave` per akun/slot/revisi; tidak ada penggabungan otomatis per pemain atau per kolom statistik (`games`, `goal`, `assist`). Riwayat revisi bersifat immutable. Ini berarti dua perangkat yang berangkat dari baseline sama tidak dapat diam-diam saling menimpa: hanya upload pertama yang dapat menaikkan revisi; upload kedua menerima HTTP 409 dan masuk alur tinjauan konflik.
- Backend mengunci transaksi per `account_id + slot_id` dengan advisory transaction lock, membaca revisi terakhir, membandingkan `X-KeeyX-Expected-Revision`, lalu insert revisi baru dalam transaksi. Pemeriksaan `.Xsave` memvalidasi gzip, envelope KeeyX, schema save, tabel, jumlah baris, dan bentuk row; payload disimpan utuh beserta SHA-256. Download versi lama tidak mengubah Cloud head.
- Klien menyimpan baseline revisi per akun, menolak upload pertama jika slot Cloud sudah berisi data, menggunakan write-ahead journal (base revision + SHA-256) untuk memulihkan status upload yang responsnya hilang, dan hanya menganggap upload committed jika revisi naik tepat satu dan digest cocok. Konflik tidak memutasi save lokal; pengguna harus memilih pertahankan lokal atau pulihkan Cloud secara eksplisit.
- Restore mengunduh dan memvalidasi `.Xsave`, memeriksa sesi akun serta identitas/change count save aktif sebelum pemasangan, menulis jurnal pemulihan terenkripsi terlebih dahulu, lalu baru mengaktifkan save. Baseline Cloud baru ditandai setelah autosave lokal berhasil. Jika pengguna memulihkan revisi historis yang lebih lama, upload berikutnya akan mendeteksi perbedaan terhadap Cloud head terbaru dan meminta tinjauan, bukan menimpa otomatis.
- Tes yang sudah ada mencakup compare-and-swap dua perangkat (`twoDevicesStartingFromSameRevisionOnlyAllowOneUpload`), local edit saat upload/download, pergantian akun saat download, baseline revision policy, dan recovery digest. Backend memiliki suite `cloud-career-saves.test.mjs` untuk validasi aturan penyimpanan Cloud.
- Batas cakupan/celah tes: alur produksi UI di `GameScreens` menjalankan rangkaian upload/restore sendiri dengan `CloudRevisionPolicy` dan `CloudUploadRecoveryPolicy`; `NativeCloudSaveCoordinator` adalah abstraksi terpisah dan tesnya tidak dengan sendirinya membuktikan seluruh alur UI. Belum ada tes integrasi yang mengikat perubahan statistik karier nyata ke payload cloud lalu memulihkannya kembali melalui alur UI. Rekomendasi tahap berikutnya: tambah tes integrasi untuk snapshot yang memuat `games/goal/assist`, upload, konflik dua perangkat, dan restore—tanpa membuat fitur merge otomatis.
- Keputusan: **jangan merge statistik otomatis**. Untuk `.Xsave` karier offline, pertahankan konflik eksplisit dan riwayat versi agar statistik, roster, transfer, dan keadaan karier tidak tercampur atau dijumlahkan ganda.
- CI run #1413 (`50970887990`) selesai dengan status **cancelled** setelah JVM unit tests sukses; compile debug APK dibatalkan dan backend validation dilewati. Run baru pada commit dokumentasi `5a025465439d9e488f251f1d683b74591f32c725`, #1414 / `50971085992`, telah menyelesaikan JVM unit tests dan sedang compile debug APK; backend validation masih menunggu. Jangan klaim build/backend lulus sebelum run selesai.
- Berikutnya: setelah CI #1414 selesai, tambahkan tes integrasi khusus payload statistik karier pada cloud sync, lalu verifikasi build dan backend. Jangan mengulang audit mekanisme konflik/revisi/restore di atas kecuali ada perubahan atau regresi.
- Branch kerja tetap `KeeyX-Update`; `main` tidak disentuh.

## 22 Desember 2026 — Validasi Cloud Sync dan tahap UI Pelatih

- CI #1416 / run `50971391632` pada commit `94830befd526ded35ad299ca4f2fe64319f062ee` **SUCCESS**: Native JVM unit tests, compile native debug APK, dan cloud `.Xsave` backend validation seluruhnya lulus. Ini memvalidasi tes baru `NativeCloudSaveCareerStatsTest` untuk snapshot statistik karier, konflik dua perangkat, dan restore.
- Audit konflik Cloud Sync statistik karier ditutup untuk saat ini. Tidak ada merge otomatis; konflik revisi eksplisit dipertahankan. Jangan mengulang audit ini tanpa perubahan/regresi.
- Tahap UI berikutnya dipilih dari daftar selisih lama: **Pelatih**. Di `GameScreens.coachProfile()`, indikator statis kini diganti kontrol slider inline 0–90, angka dan nilai keseluruhan diperbarui saat slider digeser, tombol `Simpan kemampuan`, dan `Maksimalkan semua (90)`. Edit nama/data lengkap tetap tersedia lewat layar editor lama.
- Commit implementasi UI: `f22bd77d18262b25ddf3da727f678697fc1f11dc` — `feat: add inline coach attribute controls`.
- CI #1417 / run `50971884032` untuk commit UI tersebut **queued** saat checkpoint ini ditulis. Jangan menyatakan perubahan UI tervalidasi sebelum JVM tests dan compile debug APK selesai.
- Fokus kerja sekarang adalah menyelesaikan perbedaan UI yang masih tersisa dari index, bukan kembali mengaudit `.Xsave`. Setelah CI #1417 lulus, lanjutkan tahap UI berikutnya (prioritas: daftar Pemain — tombol tambah/hapus duplikat setelah API repository aman; atau halaman Keuangan/Sejarah) berdasarkan inspeksi kode yang diperlukan saja.
- Branch kerja tetap `KeeyX-Update`; `main` tidak disentuh.

## 23 Desember 2026 — AI spectator engine, offside, dan audit renderer

**Status kode pertandingan: fitur AI taktik + offside terintegrasi dan sudah lulus CI Android. Status aset PES18 asli: masih diteliti, belum disetujui untuk produksi.**

- Inspeksi source terbaru memperbarui catatan UI pertandingan tanggal 21 Desember yang menyebut renderer 3D belum dimulai. Implementasi renderer native **Filament sudah ada** di `FilamentMatchSceneView`; ia memuat `assets/match/keeyx_native_match.glb`, menggerakkan 22 root pemain dan joint prosedural, serta memiliki fallback Canvas. Ini belum sama dengan integrasi model pemain PES18 asli.
- Layar penonton menggunakan `AIMatchSimulation` + `PlayMatch`: kedua tim dikendalikan AI, tidak ada kontrol pemain bagi penonton, pertandingan disimulasikan pada 60 tick/detik, tersedia kecepatan tontonan 1x/2x/4x/8x, dan Skip menyelesaikan simulasi mesin yang sama. Renderer mengikuti kebijakan refresh/performa perangkat melalui `KxPerf` dan `FrameRatePolicy`; laju render bukan batas simulasi.
- Commit `9f16d3f0c54d181ef6d8a6873ac441e9fd7abc6a`: `MatchAiTactics` menambahkan respons CPU terhadap skor dan menit — mengejar ketertinggalan setelah menit 60, mengejar lebih agresif jika defisit dua gol, melindungi keunggulan pada menit akhir, dan mendorong hasil seri menuju kemenangan.
- Commit `eea57cff3d5bf0fa608fec55344ffc3e74931b85`: `MatchOffside` menambahkan pemeriksaan posisi offside untuk kedua arah serangan; AI menghindari target umpan offside dan mesin meniup offside saat pemain yang berada dalam posisi offside terlibat menyentuh bola dari snapshot saat umpan/tembakan dilepas.
- Tes deterministik taktik CPU dan offside ditambahkan. Workflow `Build KeeyX` run #604 / `51349155750` **SUCCESS** (unit test, assembleRelease, verifikasi APK, upload artefak); workflow Native unit tests #2080 / `51349155735` **SUCCESS**. Keduanya menguji commit offside `eea57cff...`.
- Batas renderer/aset tetap tegas: scene Filament saat ini menggunakan blockout prosedural; `body.skl` dengan 76 tulang belum membuktikan torso, inverse-bind, skin weights, material/UV, tekstur, serta animasi pemain yang cocok. Tidak ada aset PES18 yang boleh menggantikan produksi sebelum semua gate tersebut lulus.
- Audit `PES2018 Extra Release Asset Audit` run #25 / `51346152773`: tujuh volume RAR dan hash arsip berhasil diverifikasi; semua 36 outer CPK lolos pemeriksaan CRC/size dan STFS; TOC CPK dalam hanya lengkap pada 19/36. Tahap PESX save sebelumnya berhenti pada deklarasi ukuran data yang tidak masuk batas aman (117,923,698 byte), sehingga callname, bahasa Indonesia, dan pemeriksaan APK terlewati.
- Koreksi audit sedang berjalan pada run #29 / `51350505455`: diagnostik PESX kini melaporkan ukuran input, file type, versi, dan ukuran segmen; save yang belum dapat didekripsi ditandai `partial/pesx_rejected` tanpa menulis payload mentah, agar audit callname/bahasa/APK lain tetap dapat berlanjut. Jangan tandai hasil run #29 sukses sampai seluruh langkah selesai.
- Branch kerja tetap `KeeyX-Update`; `main` tidak disentuh.
## 23 Desember 2026 — Taktik dua sisi dan pose locomotion Filament

- Mode Watch/Skip adalah **AI-vs-AI**; karena kedua tim dikendalikan AI, respons skor kini dihitung dari perspektif masing-masing tim. Home dan away memakai rencana terpisah pada skor yang sama: mengejar ketertinggalan, memperbesar urgensi saat defisit dua gol, dan melindungi keunggulan pada menit akhir.
- Preset/gaya taktik tim pengguna tetap menjadi baseline. Modifier skor digabung dengan preset (garis serang/bertahan, probabilitas umpan, jarak tembak, dan intensitas mengejar) dan tidak menimpa pengaturan taktik yang dipilih.
- Tes MatchAiTacticsTest ditambah untuk perspektif skor kandang/tandang dan memastikan preset tetap terjaga setelah modifier situasional.
- Animasi player blockout di FilamentMatchSceneView kini memakai helper murni Java MatchAnimationPose. Ayunan anggota tubuh saat pemain diam dihilangkan; cadence dan amplitudo mengikuti kecepatan, fase tiap pemain berbeda, breathing dibuat halus, dan kiper memiliki stance siap.
- MatchAnimationPoseTest mencakup idle stabil, perbedaan walk/sprint, gerak kaki berlawanan, stance kiper, input non-finite, dan variasi fase pemain.
- Commit kode renderer terakhir: 94c184d1f64beb277a9496b907e8170b5426f3d1. Workflow Build KeeyX #614 / 51351912703: **unit test SUCCESS** pada source yang memuat pose helper dan integrasi Filament; task build APK Release masih berjalan saat checkpoint diperbarui. Jangan memakai build #608 sebagai validasi renderer baru karena run tersebut mendahului integrasi pose helper.
- Audit release PES18 run #29 / 51350505455 sudah melewati unit test audit, validasi 7 volume RAR, reassembly/hash RAR, serta pemeriksaan 36 CPK. Probe aset model/rig/tekstur/animasi sedang berjalan; tahap DpFileList/EDIT save, callname, ZIP bahasa, dan APK masih menunggu. Audit belum boleh disebut selesai.
- Branch kerja tetap KeeyX-Update; main tidak disentuh. Model pemain blockout masih bukan aset PES18 produksi; integrasi model asli tetap mensyaratkan validasi mesh, rig, skin weights, material/UV, tekstur, dan animasi.
### Artefak APK Release #614 — verifikasi file
- Workflow Build KeeyX run #614 / 51351912703 selesai **SUCCESS**: unit test, assembleRelease, verifikasi APK Release/R8 mapping, dan unggah artefak.
- Artefak ID 17670733030 berisi KeeyX-1.0.0.apk (73,783,970 byte), mapping-1.0.0.txt, dan SHA256SUMS.txt. APK hasil ekstrak diverifikasi cocok dengan checksum di dalam arsip: SHA-256 `a04fe6d0a9977ebfcdabe46c18031a4365f01df04f0ae3cfa1411ccbbef16b6c`.
- Build ini berasal dari source HEAD kode `94c184d1f64beb277a9496b907e8170b5426f3d1`; dokumentasi checkpoint setelah commit tersebut tidak mengubah source aplikasi. Ini build yang memvalidasi MatchAnimationPose dan integrasi Filament.
## 23 Desember 2026 — Selebrasi gol Filament dan finalisasi audit PES18 release

- `PlayMatch` kini menyediakan state selebrasi presentasi (`celebrationSequence`, `celebrationPlayer`, `celebrationElapsed`). Timer hanya berjalan selama stoppage dan tidak memajukan waktu pertandingan; state direset saat kickoff berikutnya.
- `MatchWorldFrame` membawa identitas pencetak gol dan waktu selebrasi ke renderer. `MatchAnimationPose` menambahkan pose scorer (angkat kedua lengan), teammate dekat (membuka lengan), lalu fade kembali ke locomotion normal. `FilamentMatchSceneView` menentukan scorer dan rekan satu tim terdekat; ini murni presentasi, tidak mengubah posisi fisika, skor, statistik, atau hasil deterministik.
- Tes tambahan: `MatchAnimationPoseTest` (scorer/teammate/fade), `MatchWorldFrameTest` (snapshot selebrasi), dan `PlayMatchTest` (timer selebrasi saat jeda tanpa mengubah clock laga). Build KeeyX #622 / run `51354904360`, source commit `9ecd01cf5ad0eeabcde3b3bad51298a2ac0c0fca`: **SUCCESS** untuk Native unit tests, Release build, APK verification/R8 mapping dan upload artefak.
- Artefak Release ID `17670649424` berisi `KeeyX-1.0.0.apk` (73,783,970 byte). APK hasil ekstrak diverifikasi terhadap SHA256SUMS di artefak: `1787196dffa7d8dff6b4d9fed4ec0c81f953dff726938bf36ec5c3efae4aa299`. Build ini mencakup selebrasi gol.
- Audit release PES18 run #29 / `51350505455`: workflow **SUCCESS** untuk keseluruhan rantai audit (7 bagian RAR, hash/reassembly, 36 paket CPK luar, probe aset, DpFileList/EDIT save, callname/bahasa, APK inventory). Hasil struktural model tetap `partial`, bukan bukti pemain siap produksi: 36/36 outer STFS verified; 35/36 inner CPK TOC parsed; 3.592 kandidat mentah / 113.694.966 byte; role counts antara lain 390 mesh-model candidates, 166 material, 2.704 DDS, 1 animation/physics candidate.
- `torso-rig-ranking.json` tidak menemukan torso candidate yang memenuhi kriteria (`torso_candidates=0`). 120 model diperiksa pada tahap model structural probe (113 lolos validasi struktur dasar, 7 ditolak/tidak didukung); kandidat tersebut belum membuktikan rig/skinning pemain. Karena itu scene Filament tetap memakai blockout dan belum mengklaim model PES18 asli.
- `0.zip` terverifikasi sebagai **technical reference only**, bukan paket produksi PES18: 69 entri termasuk 63 FMDL, 5 SKL dan 1 BIN; termasuk `body.skl`, `face.skl`, `boots.skl`, `hand_l.skl`, `hand_r.skl`. Dilarang menyalin file referensi ini langsung ke aset produksi.
- EDIT SAVE: outer CON/STFS dan data.bin terverifikasi (5.203.344 byte; 1.271 blok), tetapi deklarasi PESX header/file type tidak dapat divalidasi sehingga player table tetap tidak diparse. Laporan berstatus `partial/pesx_rejected`; tidak ada payload terenkripsi/dekripsi mentah yang ditulis. DpFileList selesai diparse (36 entri).
- ZIP callname (7 entri), `bahasa_indo.zip` (1 entri), `0.zip` (69 entri) dan APK port lama (67 ZIP entries, manifest + classes.dex + 7 native ARM64 libraries) melewati verifikasi hash/CRC. Inventaris nama entry bukan bukti bahwa paket bahasa tertentu benar-benar berisi string bahasa Indonesia.
- Parser referensi baru `tools/pes_model/pes18_reference_rig_probe.py` + unit test ditambahkan. Workflow audit kini menguji dan menjalankannya terhadap `0.zip` dengan batas file/agregat dan validasi path; parser hanya mengekstrak FMDL/SKL ke temporary directory, melaporkan mesh descriptors dan string/header SKL, tidak menyimpulkan hierarchy/inverse binds, dan tidak menyalin aset ke aplikasi. Workflow run #33 / `51355153670` sedang mengulang audit dari awal; Native unit test run `51355153698` juga masih berjalan saat checkpoint ini ditulis. Jangan klaim parser referensi selesai teruji sebelum kedua run selesai.
- Branch kerja tetap `KeeyX-Update`; `main` tidak disentuh. Status produksi: AI-vs-AI, offside, taktik skor, fisika bola dan selebrasi presentasi sudah terintegrasi; model pemain PES18 asli dan rig/skin-weight production masih menjadi gap utama.
## 23 Desember 2026 — Aksi sepak bola procedural pada renderer

- `PlayMatch` kini mengirim event presentasi deterministik untuk PASS, SHOT, TACKLE, dan SAVE (`actionSequence`, `actionPlayer`, `actionType`, `actionElapsed`, `actionDuration`). Event berasal dari aksi yang benar-benar diputuskan mesin—umpan, tembakan, slide/tekel, dan penyelamatan kiper.
- Timer aksi menggunakan fixed simulation tick dan terpisah dari renderer frame rate; snapshot `MatchWorldFrame` hanya membawa state event. `FilamentMatchSceneView` mengirim aksi aktif ke `MatchAnimationPose`, yang memberi follow-through kaki/tangan dan lean berbeda untuk umpan, tembakan kuat, tekel, serta jangkauan kiper. Selebrasi tetap punya prioritas terhadap action pose agar gestur gol tidak tercampur dengan follow-through tembakan.
- Tes ditambah pada `MatchAnimationPoseTest`, `PlayMatchTest`, dan `MatchWorldFrameTest`: pose pass/shot/tackle/save, fade kembali ke locomotion, prioritas selebrasi, event yang benar-benar dipicu melalui input mesin, timer aksi yang tidak mengubah clock laga, dan snapshot renderer.
- Build #626 / `51356164787` sempat gagal kompilasi karena nilai shin belum dideklarasikan di pose helper. Perbaikan dilakukan dengan nilai shin eksplisit. Build KeeyX #632 / `51356460390` pada source commit `d9db0292b4ac397d094a1895286925b67343dfd8` selesai **SUCCESS**: Native unit tests, `assembleRelease`, APK verification/R8 mapping dan upload artefak seluruhnya lulus.
- Audit FMDL/SKL referensi workflow #33 / `51355153670` sedang memproses probe model setelah 36 paket CPK lulus batch audit. Native unit run #2112 / `51355153698` sebelumnya **SUCCESS** untuk parser referensi baru dan compile debug; build ini terpisah dari code action animation.
- Branch kerja tetap `KeeyX-Update`; `main` tidak disentuh. APK Release #622 (`51354904360`) dengan goal celebration telah **SUCCESS**, tetapi belum memuat pass/shot/tackle/save pose yang baru ditambahkan setelahnya.
### APK Release #632 — action animations
- Artefak ID `17672097646` berisi `KeeyX-1.0.0.apk` (73.783.970 byte); APK hasil ekstrak dicocokkan dengan SHA256SUMS internal: `846f42a97e092e7046a5af85d7863e082c4016ac504ad74cdd4fbebc4163fedc`.
- Source APK `d9db0292b4ac397d094a1895286925b67343dfd8` memuat deterministic pass/shot/tackle/save action event, `MatchWorldFrame` bridge, action poses, goal celebrations dan locomotion. Unit tests, Release build dan verifikasi APK lulus.
- Audit referensi run #33 / `51355153670` masih menjalankan probe aset model/rig; belum selesai pada checkpoint ini.
## 23 Desember 2026 — Sundulan, diving kiper, dan benturan fisik

- `PlayMatch` menambah event aksi `ACTION_HEADER`, `ACTION_DIVE`, dan `ACTION_CONTACT`. Bola silang/umpan udara yang memenuhi batas tinggi dan kecepatan dapat diarahkan dengan sundulan ke rekan satu tim yang maju dan tidak offside; umpan kepala memakai lintasan bola yang sama, menulis passer/intended target, dan tetap melewati pemeriksaan offside yang ada. Tembakan hidup tidak dapat dipotong oleh sundulan pemain lapangan.
- Saat peluang penyelamatan kiper sukses, event `ACTION_DIVE` membawa arah lateral (berdasarkan posisi bola di sisi gawang). `MatchWorldFrame` menyalurkan arahnya ke Filament; pose kiper mengulurkan tangan/kaki dan root bergeser lateral sementara selama animasi. `ACTION_CONTACT` dipicu hanya oleh pemain lawan yang benar-benar saling mendekat pada jarak kontak dan kecepatan relatif memadai; ada cooldown global agar event tidak berulang setiap tick. Perpindahan dihitung dari snapshot `px/py` ke `x/y` per fixed tick, bukan dari frame rate.
- `MatchAnimationPose` menambahkan pose sundulan, diving, dan body contact; `FilamentMatchSceneView` menerapkan displacement lateral di ruang pitch. Semua merupakan presentasi deterministik: tidak menulis impuls fisika pemain, tidak mengubah hasil tekel, statistik benturan, skor, atau input pengguna.
- Tes baru pada `MatchAnimationPoseTest`, `PlayMatchTest`, dan `MatchWorldFrameTest` mencakup pose header/dive/contact, arah dive, header dari bola udara, penolakan header terhadap tembakan aktif, dan event kontak tunggal/cooldown. Native unit tests run #2128 / `51360092510` pada commit `dd7a962c070f7ac0657bf6e752ad542ae30a99f5`: **SUCCESS** untuk JVM tests, compile debug APK, validasi backend `.Xsave`, pemeriksaan sintaks server, dan All Rank leaderboard contract tests.
- Build KeeyX #635 / `51360092555` sempat gagal pada percobaan pertama karena Maven Central mengembalikan HTTP 429 saat mengunduh `org.bouncycastle:bcprov-jdk18on:1.80`; bukan kegagalan source. Failed job diulang (attempt 2) dan sedang menjalankan Gradle setup saat checkpoint ditulis. Jangan klaim Release APK baru sebelum attempt 2 menyelesaikan assembleRelease, verifikasi, dan upload.

### Penutupan audit PES18 extra release assets — run #33
- PES2018 Extra Release Asset Audit run #33 / `51355153670` selesai **SUCCESS** pada source parser `fc88cdd97c3258d835b2692afdec52cd3c9d40a5`. Semua 16 tahap workflow selesai, termasuk verifikasi 7 volume RAR, reassembly/hash RAR, audit 36 paket CPK/STFS, probe model/rig/tekstur/animasi, DpFileList/EDIT save, callname, ZIP bahasa Indonesia, APK inventory dan cleanup.
- `content.rar`: 36/36 outer package CRC/size dan STFS verified; 35/36 inner CPK TOC diparse. Probe mengambil 3.592 kandidat mentah dengan total 113.694.966 byte. Role inventory mencakup 390 mesh-model candidates, 166 material candidates, 2.704 DDS texture candidates, 18 texture-image candidates dan 1 animation/physics candidate. Status model asset inventory tetap `partial`; keberhasilan workflow berarti semua tahap dapat dilaporkan, bukan berarti setiap model lolos.
- `model-structural-probe.json`: 120 model diperiksa, 113 lolos struktur dasar MODEL v19 dan 7 ditolak/tidak didukung. `torso-rig-ranking.json` memberi `candidate_count=120`, `torso_candidates=0`. Jadi tidak ditemukan torso pemain PES18 yang memenuhi kriteria ranking; jangan mengganti blockout Filament dengan model kandidat ini.
- `0.zip` terverifikasi sebagai **technical reference only**, bukan aset produksi PES18: 69 entri; 63/63 FMDL diparse; 79 mesh descriptors; 73.922 vertex count akumulatif dari mesh records; 5 file SKL diinventarisasi. Probe tidak mengklaim decode vertex/index buffer atau bone hierarchy/inverse bind/skin-weight. `face.skl` menunjukkan bukti nama `sk_chest`, `sk_neck`, `sk_head`; `hand_l/r.skl` dan `boots.skl` menunjukkan struktur nama tulang lokal. Tidak ada file referensi yang disalin ke Android production assets.
- DpFileList terparse: 36 slot aktif dan seluruh 36 nama CPK cocok satu-ke-satu ke paket di arsip (join nama, bukan bukti game memuat paket dengan benar). EDIT SAVE container STFS dan 1.271 blok `data.bin` tervalidasi, tetapi PESX header/file type ditolak (`pesx_rejected`); player records tidak diparse dan payload mentah tidak ditulis. ZIP callname (7 entri), `bahasa_indo.zip` (1 entri), `0.zip` (69 entri) dan APK port lama diverifikasi hash/CRC/struktur tanpa menjalankan APK.
- Artifact laporan audit ID `17671949044`; hash SHA-256 archive ZIP `daecaa5a3f913b942b9b29c54e6a2b669a481bbb7429321260c42121a881e228`.
- Branch kerja tetap `KeeyX-Update`; `main` tidak disentuh. Renderer Filament masih procedural blockout; integrasi model PES18 produksi tetap menunggu model torso, rig, transform/inverse binds, skin weights, mesh, material/UV, tekstur dan animasi yang semuanya terbukti kompatibel.
### APK Release #635 — heading, dive, dan contact animations
- Build KeeyX #635 / run `51360092555`, attempt 2, source commit `dd7a962c070f7ac0657bf6e752ad542ae30a99f5`: **SUCCESS**. Native JVM tests, signed `assembleRelease`, APK/R8 verification, dan upload artefak lulus. Percobaan pertama terkena HTTP 429 sementara dari Maven Central saat resolusi `bcprov-jdk18on:1.80`; failed job diulang dan berhasil tanpa perubahan source.
- Native unit tests #2128 / run `51360092510` pada source commit yang sama: **SUCCESS** pada seluruh tahap — JVM tests (termasuk aerial header, shot header lockout, contact event, keeper dive direction), compile debug APK, `.Xsave` backend validation, server syntax, serta All Rank leaderboard contract tests.
- Artefak Release ID `17675171262`, `KeeyX-1.0.0.apk` berukuran 73.783.970 byte. File hasil ekstrak dicocokkan dengan `SHA256SUMS.txt` di artefak: SHA-256 `30aeb252d2648e91bb236deee4ce362cbe77a4e1b46dce24aaa5a1c222964ce9`.
- Source `dd7a962...` menambahkan `ACTION_HEADER`, `ACTION_DIVE`, dan `ACTION_CONTACT`; pose sundulan, diving kiper dengan displacement lateral, dan body-contact brace pada renderer. Event kontak dihitung dari delta posisi per fixed tick dan dibatasi cooldown; aksi heading memakai target yang tidak offside dan tidak memotong tembakan yang sedang hidup.
- Branch HEAD dokumentasi setelah checkpoint ini `b0591fa7968620b9971408e89bc82f84b3d12458`; code source build tetap `dd7a962c070f7ac0657bf6e752ad542ae30a99f5`. `main` tetap untouched.
## 23 Desember 2026 — Kamera siaran dua sumbu dan smoothing time-based

- `MatchCameraRig.java` memindahkan follow camera dari nilai konstan per render frame ke filter deterministik berbasis waktu simulasi (`1 - exp(-rate * dt)`). Fokus mengikuti posisi bola pada sumbu X dan Z, dibatasi ke rentang siaran lapangan agar framing tidak meloncat ke tepi. Perubahan tetap berjalan pada sim-time, sehingga 60 Hz dan 120 Hz menghasilkan posisi kamera yang sama untuk elapsed simulation time setara.
- `FilamentMatchSceneView` menghapus state lama `cameraX`, menginisialisasi kamera pada pusat lapangan lewat `cameraRig.reset()`, lalu memperbarui kamera tiap snapshot dari bola. Saat clock pertandingan mundur (fixture/replay baru), rig kembali ke pusat. Tidak ada perubahan pada laju sim tick atau refresh cadence renderer.
- `MatchCameraRigTest`: cakupan mengikuti bola pada kedua sumbu, kesetaraan 60Hz/120Hz, tidak bergerak pada render sample berulang dengan sim-time yang sama, reset clock mundur, dan input non-finite tetap bounded.
- Build KeeyX #637 / run `51361932700`, source commit `3a62276c20a0eaa3ade863399fcfe25242df746a`: **SUCCESS** — unit tests, signed assembleRelease, APK/R8 verification dan artifact upload semuanya lulus. Native unit tests #2132 / run `51361932674` juga **SUCCESS** — JVM unit tests, debug APK, `.Xsave` backend, server syntax dan leaderboard contract.
- Artifact Release ID `17675625537`: `KeeyX-1.0.0.apk` (73.783.970 byte), checksum cocok dengan `SHA256SUMS.txt`: `3ff9e1408750a066f41fe4744322eb32a211fb180818256333f9ad0c567a4d8c`. File APK sudah diekstrak dan dicocokkan di `/mnt/data/KeeyX_Build_637/KeeyX-1.0.0.apk`.
- Batas validasi: CI sudah compile dan lulus tes otomatis, tetapi kamera/render belum diuji visual di perangkat fisik. Model pemain tetap procedural blockout sampai ada torso/rig PES18 yang lolos seluruh kriteria validasi.
- Branch kerja `KeeyX-Update`; `main` tidak disentuh.

## 24 Desember 2026 — Antisipasi kiper dan duel udara AI

- MatchBallPrediction.java menambahkan prediksi murni/deterministik untuk dua keadaan: titik lintasan tembakan saat mencapai garis gawang (termasuk sisi gawang kiri/kanan, batas tiang dan mistar) dan titik temu bola udara pada jendela ketinggian sundulan ketika bola turun. Horizon duel udara dibatasi 0,12–1,20 detik dan target dipotong ke dalam batas lapangan; input non-finite/bola datar ditolak.
- PlayMatch.movePlayers() memakai prediksi kiper hanya saat ada tembakan hidup dari tim lawan. Kiper bergerak lateral menuju titik lintasan, dengan komitmen respons meningkat menurut effective ability/kelelahan. Pemain pengejar dan penerima umpan udara diarahkan ke titik temu terproyeksi; pemilihan chaser juga dihitung dari titik tersebut, bukan hanya posisi bola saat ini. Semua keputusan tetap berjalan pada fixed simulation tick, bukan refresh renderer.
- MatchBallPredictionTest mencakup kedua arah serangan, respons berdasarkan ability, tembakan menjauh/terlalu lebar/terlalu tinggi, tembakan rendah, lintasan bola udara turun/naik, input non-finite dan pembatasan target. Setelah koreksi assertion arah komitmen, Native unit tests #2140 / run 51392306622: SUCCESS (578 tes JVM, compile Debug APK, validasi backend .Xsave, sintaks server, dan leaderboard contract).
- Build KeeyX #643 / run 51392306646, source commit 808365a8e5748fe8d03277b5c0fdac2ff915716d: SUCCESS — unit tests, signed assembleRelease, verifikasi APK/R8 mapping, dan upload artefak lulus.
- Artifact Release ID 17688201495: KeeyX-1.0.0.apk (73.783.970 byte). APK hasil unduh dicocokkan dengan checksum internal SHA256SUMS.txt: SHA-256 26dbff6d8625f39e611cf0895859b7b7d9472323f75001f29ac93f315e720f3c. File lokal terverifikasi: /mnt/data/KeeyX_Build_643/KeeyX-1.0.0.apk.
- Batas validasi: tes dan kompilasi CI sukses; gerakan kiper/duel udara belum diverifikasi visual pada perangkat Android fisik. Kamera/renderer tetap harus diuji perangkat, dan model pemain Filament masih procedural blockout—bukan mesh/rig PES18 produksi.
- Branch kerja KeeyX-Update; main tidak disentuh.
## 24 Desember 2026 — Blok pertahanan, marking peran, dan penjagaan sisi gawang

- MatchDefensiveShape.java menambahkan assignment marking deterministik satu-lawan-satu untuk 10 pemain lapangan: bek mendapat prioritas pertama dan memprioritaskan FW, gelandang menjaga MF/FW, lalu penyerang membantu menekan lini belakang. Pembawa bola dikecualikan dari assignment karena ditangani oleh chaser; penjaga gawang tidak pernah menjadi marker/target. Setiap lawan mendapat paling banyak satu marker, dan pemain yang terlalu jauh (lebih dari 24 m) tidak menarik pemain keluar dari blok.
- Titik marking berada goal-side (antara penyerang dan gawang yang dijaga). Pergerakan marker dibaurkan dengan target zonal agar garis tim tidak berubah menjadi kejar-kejaran penuh; bek tracking lebih ketat daripada MF/FW.
- compactLaneY() membuat lebar blok menyempit ketika bola mendekati gawang sendiri, lalu menggeser seluruh blok secara terukur ke sisi bola. Formula dicerminkan untuk arah serangan kandang dan tandang serta dibatasi dalam garis lapangan. Integrasi ada di PlayMatch.movePlayers(); buffer assignment dipakai ulang agar perhitungan marking tidak membuat array baru setiap tick.
- Tes baru MatchDefensiveShapeTest (9 tes) meliputi assignment unik, GK/carrier exclusion, prioritas bek pada FW, determinisme, batas jarak marking, goal-side, kompresi lebar, ball-side shift, dan simetri kedua arah. PlayMatchTest menambah tes integrasi pertandingan AI-vs-AI untuk memastikan marker benar-benar dipasang di simulasi.
- Build KeeyX #651 / run 51442053495, source commit 7ac5419c5dd55e7ee9e6203d0c2b08ef33f52490: SUCCESS — 588 JVM tests, 0 failures, 0 ignored; signed assembleRelease, APK/R8 verification, dan artifact upload seluruhnya sukses. Durasi JUnit 11.637s. Native unit tests #2149 / run 51442053367 juga SUCCESS: JVM tests, compile Debug APK, backend .Xsave validation, server syntax, dan All Rank leaderboard contract tests semuanya lulus.
- Artifact Release ID 17709576755: KeeyX-1.0.0.apk, 73.783.970 byte. APK lokal hasil unduh diverifikasi terhadap SHA256SUMS.txt (APK dan mapping keduanya OK); SHA-256 APK: a8817346c989402946099e269171cb27b8c29e99f24fbae57fbdeac188662cd7. Path lokal: /mnt/data/KeeyX_Build_651/KeeyX-1.0.0.apk.
- Batas validasi: seluruh tes/kompilasi CI sukses, tetapi gerakan formasi/marking baru belum diuji visual di perangkat Android fisik. Filament tetap memakai procedural blockout; belum ada torso/rig/skinning PES18 produksi yang lolos audit aset.
- Branch kerja KeeyX-Update; main tidak disentuh. Source APK di 7ac5419...; commit checkpoint dokumentasi sesudahnya hanya menambah catatan ini.


## 24 Desember 2026 — Regression replay dan CI release terbaru

- `MatchReplayTimeline.java` memisahkan state playback dari Android View. Timeline berhenti di frame terakhir dan Play dari posisi akhir kembali ke frame nol; seek, pause/resume, kecepatan 0.25–4×, elapsed cap, dan input non-finite dibatasi. `MatchReplayDialog` memakai timeline ini, memperbarui label Putar saat playback berakhir, dan menghentikan surface saat dilepas.
- `MatchReplay.Recorder` kini memperlakukan capture pertama sebagai baseline. State awal `Sepak mula`/`goalSeq=0` tidak ditulis sebagai kejadian pertandingan palsu. Perubahan event dan goal setelah baseline dicatat sekali; bila goal sequence berubah tanpa caption, event memakai fallback `Gol!`.
- Tes regresi baru: `MatchReplayTimelineTest` (restart akhir, seek akhir, pause/resume, speed/elapsed bounds, invalid frame count); `MatchReplayTest` (kickoff baseline tidak dicatat, event gol setelah baseline ditangkap sekali).
- Replay tersambung ke MatchDay: Watch dan Skip menjalankan mesin AI 60 tick/detik yang sama; hasil disimpan ke folder privat aplikasi dan dapat dibuka dari Replay tersimpan.
- Native unit tests #2242 / run `51476143371`: **SUCCESS** pada JVM tests, Debug APK compile, cloud `.Xsave` backend validation, backend server syntax, serta All Rank contract tests.
- Build KeeyX #743 / run `51476143447`: **SUCCESS** untuk Release build bertanda tangan, verifikasi sertifikat APK, R8 mapping, dan upload artifact. Release diagnostics artifact ID `17723626179`; unit test report artifact ID `17723620873`.
- Branch HEAD `9a58cc18d4dd8a3cc20dbf253e0dc4f040826f8e`; `main` tidak disentuh.
- Belum diverifikasi pada perangkat: framing/pacing renderer replay, layout layar fisik, performa/baterai, dan visual editor. Model Filament tetap procedural blockout; tato/aksesori belum diwujudkan pada mesh 3D.
