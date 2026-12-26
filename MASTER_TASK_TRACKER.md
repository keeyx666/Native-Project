# MASTER TASK TRACKER — KeeyX 1.0.0

## Audit 27 Desember 2026 — NOT READY
- P0 Native compile: FAIL pada 6b8d87ce, fix Kotlin object terisolasi faedeba0ef2c26071c9c9be2b88527e043aa960f, CI PENDING; jangan ulang test lama sebagai bukti HEAD.
- Website: PARTIAL. Dual-language static checks PASS; Pages deployment/visual responsive baru PENDING. Worker alias masih aktif. T11 long press vs double tap mismatch, unlimited backup source ada, device/persistence besar NOT VERIFIED. T05 Railway deploy SUCCESS tetapi real OTP/MFA NOT VERIFIED. T13 rights/runtime/face deformation belum lulus. Lihat DEVELOPMENT_CHECKPOINT.md.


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

**Keputusan rilis: NOT READY.** Freeze fitur baru; selesaikan blocker. Status tidak dihitung dari jumlah phase. PASS hanya scope teruji; PARTIAL = ada bukti implementasi/tes tetapi gate belum penuh; FAIL = ketidaksesuaian teramati; NOT TESTED = bukti belum ada.

| ID | Directive | Prioritas | Status | Bukti / langkah berikut |
|---|---|---|---|---|
| T01 | 10,16,24 | P0 | PARTIAL | 70 root tree branch dibandingkan, 10 branch difingerprint file Java/resources dan backend. FEATURE_MATRIX.md. Review per-file kandidat yang berbeda; jangan ulang file identik. |
| T02 | 3,9,12 | P0 | PARTIAL | Live dan non-Live sudah server-authoritative di source; CI Native 51964192481, backend 51964016326. Jangan reimplementasi PHASE401 result path. Uji dua perangkat/staging, reconnect, replay dan idempotensi tanpa transaksi nyata. |
| T03 | 5,12,15 | P0 | PARTIAL | Strict Xsave reader/signature, autosave, cloud CAS; tes Native/Backend lulus. Competitive save sengaja fail-closed. Pertahankan; bukti trusted server roster/lineage serta recovery drill masih diperlukan. |
| T04 | 6,14 | P0 | PARTIAL | Riwayat dan banding pembatasan chat, keputusan independen, panel dan rollback audit diuji. Sanksi akun lintas layanan belum tersedia. Lanjut staging dengan dua operator. |
| T05 | 3,8 | P0 | PARTIAL | Verifikasi MFA admin menunggu hasil eksplisit. PostgreSQL 16 dan tes MFA lulus. Recovery sintetis 057 saja. Perlu enrollment owner, inbox nyata dan pemulihan staging setelah 058. |
| T06 | 7 | P0 | PARTIAL | NativeVipFeatureGate memakai verified entitlement; backend docs mencatat server VIP. Uji kedaluwarsa/revocation, offline boundary, sandbox receipt; jangan deploy atau menjalankan transaksi uang nyata. |
| T07 | 3,17 | P0 | PARTIAL | 51974114840 lulus hingga 1.000 VU pada dua pool. Ulangi pada staging karena variasi antar-run dan p95 unggah pool 20 mendekati 3 detik. |
| T08 | 5,13 | P0 | PARTIAL | app/build.gradle memakai R8, signing eksternal; integritas APK/device belum diuji. Audit build config: obfuscation password data pack bukan encryption; jangan treat sebagai secret boundary. |
| T09 | 9,14 | P1 | PARTIAL | JVM NewCareerTest mencakup jadwal dua leg, 11+13 dari 30, simulasi otomatis satu musim, arsip dan pembukaan musim kedua. Verifikasi pertandingan di perangkat, transfer, liga online dan reconnect masih terbuka. |
| T10 | 1,2,18 | P1 | PARTIAL | Native Java + layout/ThemeManager, GameScreens, MainActivity terdeteksi. Legacy dipertahankan read-only. Verifikasi dashboard, tiga dunia, dialogs, kontrol, responsive portrait/landscape; compare referensi visual yang dimiliki user, bukan interface game pihak ketiga. |
| T11 | 1,2,7,17 | P1 | PARTIAL | MusicPlaybackService, KxMusicOverlay/Panel, audio focus/timer dan tes layout. Verifikasi device Android 12: VIP/free, foreground/background, lifecycle, volume/artwork, timer, focus Bluetooth; jangan port floating mini bar lama atau musik tanpa izin. |
| T12 | 8.1 | P1 | PARTIAL | Pilihan sistem, ID/EN, fallback EN, sinkronisasi akun, notifikasi musik, panel banding pemain dan 195 kunci XML. Lanjut string dinamis, email, dua perangkat, offline dan notifikasi aktual. |
| T13 | 4,9 | P1 | PARTIAL | Validasi manifest dan kesesuaian assets/ APK teruji pada fixture sintetis. Belum ada persetujuan per aset, pengujian APK rilis, renderer 3D atau performa perangkat. |
| T14 | 8,17,18 | P1 | NOT TESTED | Crash/ANR, fps/RAM/suhu/baterai, talkback, onboarding, perangkat fisik, monitoring/rollback; bukti runtime belum tersedia. |
| T15 | 19,22 | P0 | NOT TESTED | Signed release 1.0.0 pada source terintegrasi belum terbukti; release notes, privacy/terms, dependency/asset license evidence, final APK/device smoke test dan rollback wajib terakhir. |

## Urutan batch lanjutan (tanpa rework)
1. Selesaikan verifikasi PHASE401 di staging dua perangkat, trusted competitive-save fail-closed, moderation dan keamanan; jangan ulang replay engine yang sudah lulus.
2. Lengkapi autentikasi inbox/MFA, sandbox VIP, backup recovery; baca artifact capacity dan catat metrik terbaru.
3. Verifikasi integritas tiga dunia dan freeze simulasi-only/points-only; bandingkan source UI/audio cabang yang berbeda.
4. Perbaiki mismatch locale; lakukan regresi visual, musik, dan gameplay perangkat. Validasi aset original/berizin dan 3D runtime.
5. Baru final release gate. Jangan menerbitkan APK atau mengubah main sebelum lolos.

## Catatan scope
Audit ini inventory seluruh 70 root tree, perbandingan blob pada 10 branch utama, pembacaan selected source dan verifikasi CI. Bukan audit line-by-line seluruh repo, bukan device/staging run baru. Modul taruhan historis tidak diaudit untuk diaktifkan; dilarang menjadi bagian rilis. Belum ada bukti hak distribusi aset pihak ketiga.

## Addendum integrasi Final → GPTX (26 Desember 2026)
Catatan historis sebelum implementasi F04. F01 / T01 tetap PARTIAL. Baseline: Final 64cf3af219f9db497e763fad73eeaf0b9ba0dce7, GPTX d1cd6485f6f564dc436144c6de6afa8544a5c26b. Inventaris tree Java/res/test/backend terverifikasi; §25 directive menetapkan F01–F06. Jangan menganggap 971/507 commit sebagai jumlah tugas. Next: klasifikasi delta semantik yang sah, lindungi target-only dan jalankan P0; T12 masih FAIL pada kedua branch. Gate release tetap NOT READY.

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

### F06 — Fast-track CI (PARTIAL)
Reuse existing CI for automatic tests and debug compilation; evidence artifacts link SHA/run/job. Capacity remains opt-in, test APK distribution and release gated. Updated configuration PENDING; no task marked PASS or release-ready. See DEVELOPMENT_CHECKPOINT.md.


## UI/UX redesign initial implementation • 26 Dec 2026
**Code/test HEAD validated by CI:** `5598b66009974b416f72eaa5d6f48fef644bfb97`  
**Documentation status:** subsequent commits after the validated code SHA contain documentation/evidence updates only.  
**Design source:** `docs/KEEYX_UI_REDESIGN_SPEC.md`  
**Release state:** **NOT READY**

- `7ea8f145990321b2648aca00f2af85a7679a1bef`: aligned visible brand copy in dashboard, shell, splash, world selector and login; introduced the initial active-roster three-player spotlight; added the redesign specification; reconciled the capacity workflow contract test.
- `e0e1aafae9ff6e1023b034db9d3cd9d1ada9d189`: removed the “KEEYX FOOTBALL SYSTEM” selector label and corrected the capacity test to its working-directory-relative `ops/capacity-loadtest.mjs` path.
- `5598b66009974b416f72eaa5d6f48fef644bfb97`: updated the splash asset contract test to the approved tagline and slogan.
- Native CI [51980208994](https://github.com/keeyx666/Native-Project/actions/runs/51980208994): **SUCCESS** at current HEAD. JVM tests, PESDB tooling, native debug APK compile/identity, .Xsave validation, backend syntax and All Rank contract tests passed. No release signing or APK publication was performed.
- Backend CI [51980141018](https://github.com/keeyx666/Native-Project/actions/runs/51980141018): **SUCCESS** at parent `e0e1aaf`; backend sources and backend test contract are unchanged in current HEAD `5598b66`. Node test suite and isolated PostgreSQL 16 migration/concurrency checks passed.
- Capacity remains manual `workflow_dispatch`, restricted to `keeyx-gptx`. The 1,000-VU result [51974114840](https://github.com/keeyx666/Native-Project/actions/runs/51974114840) belongs to earlier SHA `e1ab9fa`; it was not rerun on the current UI commits. Do not treat it as fresh capacity evidence.
- The dashboard spotlight uses actual active-squad player IDs and the existing photo/PESDB mapping; absent images retain the current silhouette. It is a portrait/photo component, not a 3D player renderer and not an automatic carousel.
- Full page-by-page redesign, distinct premium world-card treatments, complete floating volume/music action-contract consolidation, device screenshots, Android 12 audio/overlay runtime, physical-device accessibility/performance, 3D runtime, asset rights and signed release remain open. T10/T11/T13/T14/T15 remain PARTIAL or NOT TESTED as appropriate.


## UI redesign batch 2 • three world entry cards
- Code SHA: `0f52f936bcb56a2dfcd1c7920d40dd08ab9ebee2`.
- Replaced generic quick-action tiles on the world hub with separate X LEGACY (blue), X LEAGUE (cyan), and X MAJESTY (gold) cards. Labels/routes remain tied to the existing world handlers; no mode logic or server rules changed.
- Native CI [51980962182](https://github.com/keeyx666/Native-Project/actions/runs/51980962182): **SUCCESS** at `0f52f936bcb56a2dfcd1c7920d40dd08ab9ebee2`. JVM tests, PESDB tooling, debug APK compile/identity, .Xsave validation, backend syntax and All Rank contract tests passed.
- This validates source compilation/contracts, not visual QA on physical portrait/landscape devices. Full redesign remains partial and release remains NOT READY.


## Unified volume HUD and common UI polish • code/test SHA `38d2754b4f4de266a48a97a0332d536b3299358e`
- One floating orb: short tap opens the KeeyX volume HUD with normalized live value `0–15`, a device-native stream slider, +/- and mute. A 520 ms long-press opens the existing `KxMusicPanelActivity`; drag still repositions/docks the orb. Expanded action is labelled **BUKA PANEL MUSIK** with close (×).
- Existing VIP/overlay permission ownership and playback services are retained; no new music engine or second floating orb was introduced.
- Native CI [51982551225](https://github.com/keeyx666/Native-Project/actions/runs/51982551225): **SUCCESS** at `38d2754b4f4de266a48a97a0332d536b3299358e`. Repository/source hygiene, synthetic asset checks, all JVM tests, PESDB tooling, debug APK build/identity, .Xsave, backend syntax and All Rank contracts passed.
- Common native design tokens were refined; world selector accents are X LEGACY blue, X LEAGUE cyan, X MAJESTY gold. Default UI remains navy/blue/cyan without purple.
- Device-specific Android 12 overlay/audio/Bluetooth/accessibility, screenshot QA, 3D deformation, asset-rights approval and signed release remain unverified. Release remains NOT READY.


## Responsive native UI batch • code/test SHA `0c29d0f8d6ef0f9f33d6068ffd1c46eae026efb0`

- Added measured viewport breakpoints for compact phone portrait, narrow landscape and tablet layouts. Dashboard grids and shared table columns no longer rely on orientation alone.
- Career editor forms stay stacked where usable landscape width is insufficient.
- X LEGACY dashboard requires 760dp before a main/side split; standings requires 900dp before showing the fixed matchday side panel beside its table. Narrower screens stack those surfaces and preserve horizontal table scrolling.
- Native CI [51985107148](https://github.com/keeyx666/Native-Project/actions/runs/51985107148): **SUCCESS** at this code/test SHA. Full native unit/contract suite and debug compile/identity passed.
- Screenshot-based portrait/landscape QA, Android 12 runtime, physical-device accessibility/performance, 3D runtime and asset-rights sign-off remain unverified. Release remains NOT READY.


## Responsive Master League follow-up • code/test SHA `7cd04268cd81b1b8d43ec58246bbd583b25f72cc`
- Calendar split: 640dp minimum usable viewport.
- Results split: 600dp minimum usable viewport.
- Squad pitch/substitutes split: 680dp minimum usable viewport.
- Narrower landscape viewports use vertically stacked content rather than compressed side panels. Each threshold has dedicated unit and source-contract regression coverage.
- Native CI [51985690517](https://github.com/keeyx666/Native-Project/actions/runs/51985690517): **SUCCESS** at this code/test SHA.
- Physical device QA, screenshot review, Android 12 runtime, 3D renderer, rights and signed-release gates remain open. **NOT READY**.


## T11 follow-up • Audio focus / equalizer / floating notification
- Code SHA: `fa7cc2b538c3902e1afabe5b332eaf89235a53d3`.
- Fix: stop eager focus reacquisition on focus loss; automatic restart now requires the opt-in external media-session observer to have seen an external player and then confirm it idle. External idle transitions are debounced; observer disconnect no longer counts as video completion.
- Equalizer: retain native Android `Equalizer`/`BassBoost`/`LoudnessEnhancer` effects bound to the active `MediaPlayer` session; read back band gains and enabled state so UI status reflects applied values rather than saved slider values.
- Overlay notification: demote `VolumeService` from special-use foreground service to normal overlay service, removing its redundant notification ID 74. The actual music MediaSession notification (ID 41) remains. Android/Gboard “Pilih metode masukan” is outside KeeyX and unchanged.
- Native CI `51992395625` was triggered by the final code push; result pending at documentation update. Android 12 device, Bluetooth/TWS and audible EQ verification remain NOT TESTED. No release/signing/deployment.


### T11 follow-up validation result • final code commit 158eda5f34ef95ee867002d5a1072b11a8d209df
- Native CI run: https://github.com/keeyx666/Native-Project/actions/runs/51992666127 — SUCCESS.
- Repository hygiene audit, asset-rights fixtures, native JVM unit tests, PESDB Release Data Pack tooling tests, debug APK compilation, APK identity check (com.keey.x, 1.0.0), cloud save backend tests, backend syntax and All Rank leaderboard tests: all passed.
- Run #4196 first exposed one stale HUD regression assertion that still expected /15 text and old panel layout. The test was updated to assert the actual no-number volume-meter orb and no overlay FGS notification; run #4198 passed.
- Still pending outside CI: verify external video playback/focus return, audible EQ curve, route stability over Bluetooth/TWS and overlay lifecycle on the Xiaomi Android 12 device.
