# DEVELOPMENT CHECKPOINT — aktif

## Verifikasi lanjutan website — 27 Desember 2026 (WIB)

- HEAD sumber yang diverifikasi: `421cb14914cb31d59950c90d025fc24f0c280c7b` pada `keeyx-gptx` (commit perbaikan landing ID/EN); audit riset mendalam membaca SHA lama `6b8d87ce`, bukan HEAD saat ini. Tidak ulang perbaikan karena sudah ada.
- PASS source: kedua halaman merujuk hero-stadium.webp, memuat tepat empat fitur unik, kedua slogan, dan katalog VIP tetap; CSS breakpoint 1050/860/460px serta reduced-motion tersedia. WebP asli: hero 76.818 B (blob `7dd36994ce18b0dbe56146aabf3f717801cee669`), feature 32.868 B (blob `64b1c7eb3ba8dc16435f6a105fb64c8bf0cf4485`); actual length dan header RIFF/WEBP cocok. Total gambar 109.686 B. Tes statis lokal sebelumnya PASS.
- PASS deployment pipeline **sebelumnya** (yang telah diizinkan user): [Pages run 52007377189](https://github.com/keeyx666/Native-Project/actions/runs/52007377189), job 160801400483; checkout, upload dan deploy SUCCESS. `.github/workflows/website-pages.yml` menerbitkan direktori website melalui GitHub Pages jika push mengubah website/** atau workflow tersebut. Batch saat ini dokumentasi saja, tidak memicu deploy website baru.
- PASS Native CI pada source tersebut: [run 52007377177](https://github.com/keeyx666/Native-Project/actions/runs/52007377177) job 160801400796; JVM, fixture, Data Pack tooling, debug compile/identity dan pemeriksaan backend SUCCESS; menggantikan FAIL compile Filament lama. Tidak ada build baru pada batch ini; bukan bukti runtime atau signed release.
- PARTIAL visual: riset read-only setelah commit sebelumnya melaporkan domain publik memiliki 4 kartu dan WebP bola stadion; belum mencocokkan screenshot desktop/mobile dengan referensi. Pembacaan ulang domain melalui web tool tidak tersedia dalam batch ini, jadi kesamaan exact deploy/live dan performa Android tetap NOT VERIFIED. Jangan mengklaim visual final.
- Next: verifikasi manual tampilan di domain publik dari desktop dan Android portrait/landscape, tanpa deploy atau mengubah Cloudflare, main, branch lain, versi 1.0.0 maupun workflow.


## Audit aktif — 27 Desember 2026 (WIB) • 1.0.0 • NOT READY

Source snapshot: `6b8d87ce254bc143e3099a8b1468ae0d565aac2f` (keeyx-gptx). Guarded update hanya ke keeyx-gptx, tanpa merge/branch baru, perubahan main, KeeyX-Final atau KeeyX-Resend-OTP. Versi tetap 1.0.0; pertandingan simulasi-only, kompetisi poin tanpa taruhan.

### Bukti audit read-only
- Main `84d3deae6e61b11175dd5f69ff459522d2acbf3c`, Claude `7ccc5b2d13a50e4725b97360a0d439fe6b115b5d`, Final `64cf3af219f9db497e763fad73eeaf0b9ba0dce7`, OTP `f55c31c484cdedec8198f37e307a13b5bbb9b320`. GPTX 272 commit di atas Claude; Final 971 ahead/635 behind dan OTP 565 ahead/635 behind relatif GPTX. PR #58 dan #59 open draft, mergeable=false (835 dan 190 file dari metadata PR); jangan merge besar. Metadata base PR masih menunjuk SHA historis Claude; compare HEAD aktual lebih berwenang.
- [Native CI 52005494486](https://github.com/keeyx666/Native-Project/actions/runs/52005494486), job 160795402748 FAIL: FilamentMatchSceneView.java:36 Utils.init() non-static method called from static context; compileDebugJavaWithJavac gagal sebelum tes JVM; langkah APK dan tes selanjutnya skipped. Filament-utils-android 1.56.0 [sumber Utils.kt](https://github.com/google/filament/blob/v1.56.0/android/filament-utils-android/src/main/java/com/google/android/filament/utils/Utils.kt) adalah Kotlin object dengan init() instance. Fix terisolasi di `faedeba0ef2c26071c9c9be2b88527e043aa960f`: Utils.INSTANCE.init(), tanpa perubahan asset/renderer/gameplay. CI baru belum diperiksa.
- [Website Pages 52005493971](https://github.com/keeyx666/Native-Project/actions/runs/52005493971) SUCCESS job 160795475553. Live custom domain dapat dibuka; SVG bola datar, hero tiga baris, enam card karena 2 duplikat. workers.dev masih menyajikan situs historis yang berbeda: FAIL untuk gate penonaktifan. Tidak ada perubahan Cloudflare, DNS, CNAME atau Worker.
- Railway production (KeeyX-Resend-OTP) dan staging (KeeyX-Resend-OTP-Staging): latest API deploy SUCCESS, API dan database Online, 0 issue/failure dari environment_status (jendela default). Bukan bukti OTP inbox, MFA atau kapasitas production. Tidak ada perubahan deployment/config/secret.
- Native playlist: MusicPlaylistBackup menyatakan write incremental tanpa ceiling, queue reference bukan Binder payload penuh; masih PARTIAL untuk seluruh persistence/large-list runtime dan VIP gating. VolumeService source menyatakan single tap volume/double tap panel, tidak memenuhi spesifikasi long press; Android 12, audio focus, EQ dan crash NOT VERIFIED. Jangan menerapkan ceiling 250.
- PES/3D: phase 412 melaporkan sumber DT10 upload terpisah (12.354 player/476 team, big endian), bukan data EDIT historis 19.315/599. Ada kit material selector dan laporan runtime; tidak membuktikan validasi mapping menyeluruh atau deformasi 2.258 vertex. Tidak gunakan ulang aset pihak ketiga tanpa izin distribusi terdokumentasi.

### Website batch — PARTIAL sampai verifikasi live
- ID/EN: ganti SVG dengan original generated visual stadion/bola fotorealistis (WebP 76.818 B), empat artwork card original dalam sprite (32.868 B). Hilangkan exact duplicate Career/Compete, konsolidasi CSS navy-cyan, pertahankan kedua slogan dan 18 harga serta peringatan katalog belum checkout. Support CTA mengarah ke info dukungan di terms (kanal in-app; tidak membuat email/link Telegram fiktif). Layout mobile stacked, desktop empat card, tanpa animasi terus-menerus; CNAME tetap.
- Tes lokal `python preview/validate_landing.py preview/website` (versi repo `python tools/website/validate_landing.py`): ID/EN empat card unik, slogan, 18 harga, notifikasi katalog, semua link/anchor internal, CSS breakpoint/reduced motion, WebP container, batas ukuran dan CNAME PASS. Aset juga dibuka PIL sebagai WebP. Chromium executable tidak tersedia pada executor; screenshot responsive lokal NOT VERIFIED, perlu browser/live/Android test. Deploy Pages otomatis diizinkan user setelah tes lokal.
- Gate berikut: konfirmasi deployment Pages & tampilan desktop/mobile; retest Native CI hasil perubahan init; pertahankan manual workflows. Lanjutkan workers.dev-only melalui dashboard dengan verifikasi custom domain; prioritas kemudian T11 audio gesture/playlist/device, backend OTP staging, review bukti hak aset, release gate. Jangan menyatakan release-ready.

## Checkpoint aktif • 1.0.0 • NOT READY
Sumber terakhir e1ab9fa9770ddc7cbf540c6a96548cf3aad2337e di keeyx-gptx. Semua status PENDING terdahulu untuk batch sampai SHA ini digantikan hasil berikut.

| GitHub Actions | Hasil |
|---|---|
| [Native 51974114817](https://github.com/keeyx666/Native-Project/actions/runs/51974114817) | SUCCESS job 160695693802, JVM, fixture aset dan assembleDebug |
| [Backend 51974114810](https://github.com/keeyx666/Native-Project/actions/runs/51974114810) | SUCCESS Node dan PostgreSQL 16, termasuk tes banding terisolasi |
| [Capacity 51974114840](https://github.com/keeyx666/Native-Project/actions/runs/51974114840) | SUCCESS job 160695465314, kedua pool lulus hingga 1.000 VU sintetis |

- F02/F03 • Tinjauan banding pembatasan chat, pemeriksaan MFA admin dan tes simulasi semusim tersedia. Lanjutkan kebijakan sanksi akun lintas layanan dan tes staging dengan dua operator. Saat migrasi 058, hentikan penulis versi lama sebelum menyalin pembatasan.
- F04/F05/F06 • Periksa bahasa dinamis dan notifikasi pada perangkat, audio VIP/free, TalkBack, orientasi, stabilitas serta rendering. Perlu bukti hak distribusi untuk paket aktual. QA dan pemilik staging perlu uji dua perangkat, MFA nyata dan recovery. Belum ada signed APK, deploy atau perubahan main.
- F01 • Pertahankan keputusan FEATURE_MATRIX. Baca delta sejak SHA ini dan hasil tes di RELEASE_EVIDENCE sebelum melanjutkan. Entri lama berikut merupakan riwayat.

## Arsip checkpoint f38c861c • KeeyX 1.0.0
- Android 53e3ae90da4125b429167b2ed0ddb2aaac5a91c1 [Native 51971889167](https://github.com/keeyx666/Native-Project/actions/runs/51971889167) job 160688489077 SUCCESS termasuk JVM dan assembleDebug. Pemeriksaan lokal 33 resource chat ID/EN sesuai referensi. Bukan signed release atau bukti perangkat.
- Backend tidak berubah sejak c30c68710384121dfd278fa635d893a16640bd83. [Backend 51971243695](https://github.com/keeyx666/Native-Project/actions/runs/51971243695) Node dan PostgreSQL 16 SUCCESS, [capacity 51971243752](https://github.com/keeyx666/Native-Project/actions/runs/51971243752) SUCCESS. Lihat RELEASE_EVIDENCE untuk batas tes.
- F01–F06 PARTIAL. T12 FAIL lama sudah digantikan PARTIAL. Lanjutkan sanksi/banding akun, terjemahan menyeluruh, regresi musim penuh dan evaluasi renderer independen. QA perlu perangkat fisik untuk dua akun, chat, sinkronisasi locale, reconnect, audio, orientasi, TalkBack dan performa. Operator staging perlu uji OTP/MFA, pemulihan dan VIP sandbox. Pemilik perlu bukti hak aset dan persetujuan penandatanganan setelah gate lulus.
- Tidak ada deployment, signed APK, tag, merge atau perubahan main. Catatan baseline berikut bersifat historis.

Baseline audit 26 Desember 2026 (Asia/Jakarta) | branch `keeyx-gptx` | source HEAD `9a14cab623bfe3c35423ff108e2a9b5a0a930c08` | target 1.0.0.

- main saat awal audit: `84d3deae6e61b11175dd5f69ff459522d2acbf3c` (read-only).
- Audit ini hanya perubahan dokumentasi. Tidak ada APK, perubahan kode, deployment, migration database live, transaksi nyata atau merge.
- Acuan tertinggi: directive + instruksi user terbaru. STATUS_CHECKPOINT.md dan KEEYX_MASTER_HANDOFF.md tetap sebagai bukti historis. Top block STATUS_CHECKPOINT masih menyebut non-Live unresolved; hal itu sudah superseded oleh PHASE401 addendum + source di HEAD ini.
- PHASE401: server authoritative Live/non-Live ada dan otomatis teruji. `backend/src/server.js` memanggil simulateOnlineLiveMatch/simulateOnlineMatch; Android NativeOnlineApiClient.reportServerResult dan GameScreens.applyServerResultReceipt. Migration 056 persist receipt. Bukan PASS penuh: physical two-device E2E belum diuji, competitive save fail-closed, sanctions/appeal belum selesai.
- Native HEAD PASS run 51964192481; backend PASS run 51964016326 (app/backend/.github identik dengan HEAD; hanya CHANGELOG.md dan docs berbeda); capacity PASS run 51963670962 (backend hanya README berbeda dari HEAD; artifact 17918052943).
- Mismatch baru: KeeyXLocale fallback id dan hanya dua pilihan, melanggar requirement fallback en + System Default.
- Branch scan 70/70 root trees; 10 branch comparison blob-level. Tidak ada bukti bahwa seluruh fitur telah dimigrasi. Tidak ada full visual legacy parity test.
- Next: T02/T03/T04/T05/T06/T07/T08 P0, lihat tracker; jangan mengulang implementasi result engine, strict import atau clean-install yang sudah punya bukti bila source/kontrak tak berubah. Kemudian T09–T14, terakhir T15.
- Gate manusia/owner: test fisik Android 12 dan perangkat kedua, staging inbox/MFA, approval distribusi aset, konfigurasi test aman serta test release signing ketika seluruh blocker selesai. Jangan mengubah branch produksi OTP.
- Status: NOT READY FOR RELEASE.

## Handoff update template
Tanggal, branch, SHA source, SHA commit perubahan, task ID, file berubah, tes dan run ID, status PASS/PARTIAL/FAIL/NOT TESTED, limitasi, blocker berikut, risiko. Jangan menyalin ulang seluruh riwayat.

## Addendum 26 Desember 2026 — integrasi Final khusus
- HEAD sebelum doc update: GPTX d1cd6485f6f564dc436144c6de6afa8544a5c26b; Final 64cf3af219f9db497e763fad73eeaf0b9ba0dce7; main 84d3deae6e61b11175dd5f69ff459522d2acbf3c (read-only).
- Directive v1.1 §25 kini menetapkan batch F01–F06, dengan inventaris tree aktual dan keputusan awal di matrix. Source P0 tidak berubah; T12 masih FAIL kedua branch. Tidak ada merge/port source, CI baru atau APK.
- Next: F01 klasifikasi semantik kandidat sah, kemudian F02 P0; F04 locale dapat dikerjakan setelah dependencies dipastikan tanpa mengulang yang identik. T01 PARTIAL; release NOT READY.

### F01 • T01 PARTIAL
Perbandingan 8de5e4c9 / 64cf3af2 di FEATURE_MATRIX.md. Delta sejak d1cd6485 dokumentasi saja. Review semantik selektif berlanjut, tanpa merge.

### F02 • PARTIAL
T04 review chat atomik dan proteksi replay. backend/src/global-chat.mjs, server.js dan test/global-chat.test.mjs. node --check dan 8/8 tes chat + cursor lokal lulus (mock DB). Staging, banding, recovery dan gate P0 lain tetap terbuka.

### F03 • PARTIAL
T09 perbaiki cadangan ke-13 pada LocalMatch, GameScreens dan MatchDay. Kedua branch memotong daftar lokal. Pertahankan simulasi otomatis dan viewport GPTX. NewCareerTest menutup batas pemain ke-24/25, menunggu CI dan uji orientasi perangkat.

### F04 • PARTIAL
T12 pilihan sistem tersimpan terpisah dari bahasa efektif, fallback EN. KeeyXLocale, Lang, MainActivity, GameScreens, KxPanels, resources ID/default, tes locale. XML valid. Sinkronisasi akun, cakupan terjemahan, audio dan restart perangkat belum terbukti.

### F05 • PARTIAL
T13 tools/asset_rights memeriksa deklarasi izin, bukti, mapping dan checksum. python3 -B -m unittest discover -s tools/asset_rights 7/7 lulus sintetis. Pemilik perlu verifikasi izin aktual, mapping dan performa perangkat belum diuji.

### F06 • PARTIAL
T14 NativeModeSelector target bahasa minimal 48dp dan deskripsi pilihan aktif, MainActivity tinggi picker adaptif. Backend Actions 51970805653 success pada a3a99f695d75e9f17976c83b1ae060a5008dc6ad. TalkBack, perangkat, recovery dan signed release T15 belum diuji. NOT READY.

### F04 follow-up • PARTIAL
T12 sinkronisasi preferensi akun via AccountLanguageSync, KeeyXLocale, KxAccount, MainActivity, NativeOnlineApiClient dan backend account-language, server, migrate, migrasi 057. Login mempertahankan pilihan server, edit lokal antre per akun, perubahan jarak jauh berlaku saat Activity dibuat ulang. Tes backend account-language 2/2 mock lokal. Uji dua perangkat dan penerapan staging belum dilakukan. F02 CI 51970805653 node-tests dan postgres16-clean-install sukses sebelum 057.

### F02 chat • PARTIAL
T04 port selektif KxWorldChatScreen dan NativeWorldChatApiClient, GameScreens Online, resource world_chat ID/EN dan tes cursor. 8/8 tes backend chat lokal PASS. Antrean laporan dan blokir tersedia, uji dua perangkat, sanksi akun serta banding belum lengkap. T05 recovery sintetis lulus, lihat RELEASE_EVIDENCE.

### F02 T04 • PARTIAL
Banding pembatasan chat per akun dan peninjauan independen. Migrasi 058, chat-appeals, global-chat, server, World Chat Java dan resource ID/EN. Lokal 12/12 termasuk PostgreSQL 16 dengan dua pengajuan paralel dan dua pembatasan. Hentikan penulis lama saat cutover staging untuk menjaga konsistensi dengan tabel lama. CI PENDING. Sanksi di luar chat belum tercakup.

### F03 T09 • PARTIAL
Validasi kandang dan tandang terarah di MatchDay. NewCareerTest memeriksa rollover otomatis, arsip setiap pekan, pengulangan dan musim kedua. CI PENDING. Uji perangkat masih dibutuhkan.

### F02 T04 admin • PARTIAL
Panel Moderasi chat untuk laporan dan banding. backend/admin dan tools/moderation/admin-check.cjs. jsdom 26 lokal PASS dengan API tiruan (dismiss, validasi, pencabutan, logout). Sumber e8a29ad8aa6e61d1f0dcf55c3fee22eea4ce8e3e sebelum panel lulus Native 51972960689 termasuk assembleDebug dan regresi musim F03, Backend 51972960713 Node + PostgreSQL 16. Panel menunggu CI.

### F04 T11–T12 • PARTIAL
Lokalisasi notifikasi dan mode pemutar musik, label taktik dan pengelolaan save. MusicPlaybackService, MainActivity, KxMusicOverlay, strings dan LanguageResourcesTest. 195 kunci XML selaras lokal. CI PENDING. Panel admin sebelumnya ffc9fdb64db9030cc2119d31cb35d618ff48ac42 lulus Native 51973302812 dan Backend 51973302824. Uji perangkat belum dilakukan.

### F05 T13 • PARTIAL
Validasi isi assets/ APK terhadap manifest dan payload yang diperiksa. tools/asset_rights/check_apk.py dan test_apk.py. 9/9 tes lokal sintetis termasuk perubahan hash, duplikasi, entri asing dan berkas hilang. Belum memverifikasi APK rilis atau bukti izin. Inventaris Git 571 file app/src/main/assets belum setara isi akhir APK.

### F06 CI • PARTIAL
Tambahkan pemeriksaan fixture APK dan tes integrasi banding PostgreSQL ke test-native dan test-backend. Database sementara CI saja, tanpa signing. PENDING.

### F02 T05 • PARTIAL
Wajib menunggu keputusan MFA admin eksplisit sebelum memberikan akses. Perubahan server.js dan admin-mfa.mjs, 4/4 tes admin-mfa lokal lulus. CI PENDING. Uji perangkat MFA owner dan staging belum dilakukan.

### F06 • Fast-track CI • PARTIAL / PENDING
- Audit workflow at source e1ab9fa9770ddc7cbf540c6a96548cf3aad2337e: 52 workflow files; prior source had successful Native run 51974114817, Backend 51974114810 and isolated capacity 51974114840 (workflow conclusions, not a replacement for physical evidence).
- Reuse test-native.yml and test-backend.yml. Native CI ignores checkpoint-only edits and cancels superseded GPTX runs; Gradle dependency cache may write on GPTX. Backend jobs have bounded timeouts, read-only repository token and npm download cache (package.json key; no lockfile, no npm ci). Existing tests and temporary PostgreSQL retained.
- Native debug compilation verifies package com.keey.x and versionName 1.0.0. No signing, APK publication, soundtrack download or production secrets for GPTX. Release workflow explicitly blocked on GPTX pending final gate. Debug APK is not uploaded while asset distribution rights remain unverified.
- Capacity workflow remains existing manual workflow, default 500 VU with 100/300/1000 selectable; checks out the exact run SHA and only runs on GPTX. It is deliberately not triggered on every backend push; rerun it for substantial backend changes before declaring capacity evidence current. No staging/production deployment.
- Every CI job writes its SHA, run URL, job and observed status to Actions Summary and checkpoint artifact (14 days); Native retains existing JVM test report. No bot commits or self-trigger loops. Use final job conclusion to update tracker, retain prior evidence; expired artifact or skipped/cancelled job is not success. Manual dispatch depends on the workflow registration/default-branch trigger; push remains automatic for normal CI. No paid AI.
- Result for updated configuration: PENDING until Actions completes. T14/T15 remain PARTIAL/NOT TESTED as applicable. Physical devices, staging, full feature verification, rights and release approval remain blockers. NOT READY FOR RELEASE.


## UI redesign checkpoint • 26 Dec 2026
- Active branch: `keeyx-gptx`. Code/test SHA validated by Native CI: `5598b66009974b416f72eaa5d6f48fef644bfb97`; later commits in this checkpoint chain only update documentation/evidence.
- Commit sequence: `7ea8f145` (brand copy, initial squad spotlight, design spec, capacity-test contract alignment) → `e0e1aafa` (remove generic system label, correct workflow test path) → `5598b660` (splash assertion copy alignment).
- Native run [51980208994](https://github.com/keeyx666/Native-Project/actions/runs/51980208994): SUCCESS at current HEAD. Completed JVM tests, PESDB tooling tests, debug APK compile and identity check, .Xsave validation, backend syntax, All Rank contracts, checkpoint artifact.
- Backend run [51980141018](https://github.com/keeyx666/Native-Project/actions/runs/51980141018): SUCCESS at `e0e1aafa`; backend paths are unchanged through current HEAD. Both Node suite and isolated PostgreSQL 16 clean-install/concurrency job succeeded.
- Capacity workflow stays manual and GPTX-only. Last 1,000-VU result remains from `e1ab9fa`; it was not repeated on this batch. No new capacity claim.
- Product-visible identity is KeeyX only. Approved copy is “Your Football Career, Your Control.” and “Three Worlds. One Football Universe.”
- Initial dashboard hero is three active-roster players with stable internal IDs and the existing portrait fallback. No 3D/Filament assertion is made.
- No release signing, APK distribution, production deployment, main-branch write or merge. Release remains NOT READY. Physical-device QA, music/overlay consolidation, complete redesign, asset rights and release gates remain open.


## UI redesign batch 2 • code SHA `0f52f936bcb56a2dfcd1c7920d40dd08ab9ebee2`
- World-hub entry cards now have separate identity and color: X LEGACY blue, X LEAGUE cyan, X MAJESTY gold. Existing route callbacks are unchanged.
- Native run [51980962182](https://github.com/keeyx666/Native-Project/actions/runs/51980962182): SUCCESS at this SHA, including compileDebug, testDebugUnitTest, PESDB tooling, .Xsave validation and All Rank contract checks.
- Backend source has not changed since successful run 51980141018 at `e0e1aaf`; capacity remains manual and no new VU run was triggered.
- Portrait/landscape device screenshots, touch/accessibility review, full-page visual polish and release gates remain open. No signing or production deploy.


## Unified volume HUD / shared UI • code/test SHA `38d2754b4f4de266a48a97a0332d536b3299358e`
- Active branch remains `keeyx-gptx`; validated code/test commit: `38d2754b4f4de266a48a97a0332d536b3299358e`.
- Gesture contract: tap = volume HUD 0–15; hold 520ms = existing standalone KeeyX music panel; drag = move/dock the one combined orb. Expanded HUD includes +/- , actual media stream slider, mute, **BUKA PANEL MUSIK**, and close.
- Existing VIP and overlay-permission ownership is retained. Existing audio player/service lifecycle remains intact.
- Native CI [51982551225](https://github.com/keeyx666/Native-Project/actions/runs/51982551225): **SUCCESS** at this SHA. Audit, JVM tests, PESDB tooling, debug compile/identity, .Xsave validation, backend syntax and All Rank contracts passed.
- A stale regression test that expected the old horizontal slider/icon layout was updated to assert the new meter/gesture contract; the final complete CI rerun passed.
- Shared native tokens refined; selector accent order is blue/cyan/gold. Backend sources are unchanged since successful backend run 51980141018 at e0e1aafa; capacity remains manual and was not rerun.
- Physical-device QA, Android 12 audio/overlay lifecycle, Bluetooth/TWS route tests, 3D runtime, asset rights and release gates remain open. No signing or deployment. NOT READY.


## Responsive UI follow-up • code/test SHA `0c29d0f8d6ef0f9f33d6068ffd1c46eae026efb0`

- Branch: `keeyx-gptx`; latest validated code/test SHA: `0c29d0f8d6ef0f9f33d6068ffd1c46eae026efb0`.
- Measured-width grid logic now controls dashboard actions, summary stats and player stats; compact phone portrait no longer forces two compressed tiles per row.
- Shared native data tables gate optional landscape columns on the usable-width breakpoint. Career editor field rows use that same viewport policy, not orientation alone.
- X LEGACY standings use a dedicated 900dp wide-side-panel policy; narrower landscape keeps a horizontally scrollable standings table with matchday content below.
- X LEGACY home uses a 760dp split-dashboard threshold; phone landscape remains stacked and stat tiles use two columns until the wider threshold is met.
- Native CI [51985107148](https://github.com/keeyx666/Native-Project/actions/runs/51985107148): **SUCCESS** at this code/test SHA. JVM tests, source/rights fixtures, PESDB tooling, debug APK compile/identity, .Xsave validation, backend syntax and All Rank tests passed.
- No physical-device screenshot or Android 12 interaction validation is implied by CI. Filament 3D hero, rights, device performance/accessibility and other release gates remain open. No signed APK, deployment or release approval; **NOT READY**.


## X LEGACY narrow-landscape follow-up • code/test SHA `7cd04268cd81b1b8d43ec58246bbd583b25f72cc`
- Calendar and match summary use a side-by-side layout only at 640dp usable width.
- Round-result list and scoreboard use a side-by-side layout only at 600dp usable width.
- Starting pitch and substitutes table use a side-by-side layout only at 680dp usable width.
- Below these thresholds, content stacks vertically, keeping names and fixed-width components legible on phone landscape.
- Native CI [51985690517](https://github.com/keeyx666/Native-Project/actions/runs/51985690517): **SUCCESS** at this code/test SHA. All JVM tests, source checks, PESDB tooling, debug compile/identity, .Xsave, backend syntax and All Rank contracts passed.
- Device screenshots, Android 12 runtime, touch/accessibility/performance, Filament 3D and rights/release gates remain open. No signing or deployment. NOT READY.


## Audio follow-up • code SHA `fa7cc2b538c3902e1afabe5b332eaf89235a53d3`
- Branch `keeyx-gptx`; app version unchanged at 1.0.0.
- Music focus hand-off now avoids retrying `requestAudioFocus()` immediately after an external focus loss. It waits for a positively observed external media session to become idle after a 2.2 s debounce plus a 0.7 s grace period. A transient AUDIOFOCUS_GAIN is still respected; observer disconnect is fail-closed and cannot trigger automatic music restart.
- MusicEqualizer continues using Android audio effects on the active MediaPlayer session, but now verifies band-level and enabled-state readback and reports application/control failures explicitly.
- VolumeService no longer starts a special-use foreground service or posts its separate ID 74 notification. It is restored when MainActivity is foregrounded; MusicPlaybackService continues owning the music media notification and playback lifecycle. The volume overlay may be reclaimed by Android while no playback foreground service is active; reopening KeeyX restores it.
- Native CI run `51992395625` was queued/in progress when this checkpoint was written. Physical Xiaomi Android 12, Bluetooth/TWS, external video playback and audible EQ validation are still required. Release remains NOT READY; no signed APK, deployment or main-branch write.


## Audio follow-up validation • final code commit 158eda5f34ef95ee867002d5a1072b11a8d209df
- Native CI run https://github.com/keeyx666/Native-Project/actions/runs/51992666127: SUCCESS.
- Passed: repository hygiene audit; asset-rights fixtures; JVM unit suite; PESDB tooling tests; native debug APK compile and identity verification (com.keey.x, version 1.0.0); cloud .Xsave tests; backend syntax; All Rank leaderboard contract tests.
- Run #4196 initially found one obsolete volume-HUD test expecting /15 text and legacy layout. It was corrected to the current visual-only meter/no-FGS-notification contract; final run #4198 passed.
- No release APK signing, deployment, or main-branch write was performed.
- Physical validation is still outstanding: test a third-party video for the full play duration, stop/resume ordering, explicit Play/Pause, EQ audibility and readback, speaker/headset/Bluetooth/TWS routes, plus floating-overlay restoration on Xiaomi M2007J20CG Android 12. Release remains NOT READY until these device checks are recorded.
