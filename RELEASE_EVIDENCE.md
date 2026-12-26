# RELEASE EVIDENCE — KeeyX 1.0.0

## Audit 27 Des 2026 — sumber 6b8d87ce254bc143e3099a8b1468ae0d565aac2f
- Native CI 52005494486 FAIL karena compileDebugJavaWithJavac (Utils.init() non-static); fix kandidat faedeba0ef2c26071c9c9be2b88527e043aa960f; CI hasil fix PENDING. Website Pages 52005493971 SUCCESS; visual mismatch dan duplikasi terkonfirmasi di domain live. Static validation ID/EN PASS untuk batch baru; browser lokal tidak tersedia; deployment/visual baru PENDING.
- Production/staging Railway Online, API deploy SUCCESS; real OTP/MFA dan kapasitas production NOT VERIFIED. workers.dev masih aktif, custom domain bisa dibuka. No DNS/config mutation. Lihat DEVELOPMENT_CHECKPOINT.md untuk bukti dan limitasi.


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

**Release decision: NOT READY FOR RELEASE.** Semua tautan adalah run aktual yang dibaca via GitHub Actions API; status job/step diperiksa, bukan menyalin klaim phase. Tidak menjalankan CI baru atau mengunduh artifact pada audit ini.

| Evidence | SHA yang diuji | Status | Scope aktual |
|---|---|---|---|
| [Native 51964192481](https://github.com/keeyx666/Native-Project/actions/runs/51964192481) | 9a14cab623bfe3c35423ff108e2a9b5a0a930c08 | PASS | Job unit-tests: hygiene/native source boundary, JVM, tooling Data Pack, upload test report, Debug APK compile, cloud Xsave backend tests, server syntax, All Rank contracts — semua success. |
| [Backend 51964016326](https://github.com/keeyx666/Native-Project/actions/runs/51964016326) | ea408c170398ea6f2771f8e82cf47ffd330f4c54 | PASS | Node tests + PostgreSQL16 clean install, critical schema contracts. Root trees dibandingkan: hanya CHANGELOG.md dan docs berbeda dari audit HEAD. |
| [Native 51963670978](https://github.com/keeyx666/Native-Project/actions/runs/51963670978) | 21b72f862b46dfdce5e5cb16e348f02f32b0f47f | PASS | Native automated suite untuk PHASE401 combined online replay. |
| [Backend 51963670958](https://github.com/keeyx666/Native-Project/actions/runs/51963670958) | 21b72f862b46dfdce5e5cb16e348f02f32b0f47f | PASS | Node tests + complete migration chain through 056 clean DB, schema check. |
| [Capacity 51963670962](https://github.com/keeyx666/Native-Project/actions/runs/51963670962) | 21b72f862b46dfdce5e5cb16e348f02f32b0f47f | PASS (isolated) | disposable PostgreSQL16, localhost SMTP sink, staged live-sync/mixed/cloud/OTP load pool 10 & 20, compare pool, enforce gates, upload report — all steps success. Compared backend tree recursively with HEAD: only README.md differs. |
| [Native 51964147230](https://github.com/keeyx666/Native-Project/actions/runs/51964147230) | 13f4face54de94124f69a6e5d32c208b356ff156 | CANCELLED | Not counted as PASS; later HEAD Native success. |

Capacity report: artifact ID 17918052943, name keeyx-backend-capacity-staging, size 14,560 bytes, digest sha256:a5a1b95685e184ff72608be43ffb3961ae221504943b1a61d5504536575d91b2, not expired at audit. Artifact contents and exact latest VU/percentiles/throughput/error rate NOT READ; retrieve before making metric claims. Prior handoff figures are historical, not production SLO. No real-world concurrent-user test or inbox delivery certification.

## Source evidence (immutable audit HEAD)
- [app/build.gradle](https://github.com/keeyx666/Native-Project/blob/9a14cab623bfe3c35423ff108e2a9b5a0a930c08/app/build.gradle): versionName defaults 1.0.0, versionCode 10008, applicationId com.keey.x, SDK 26/35, Java 17, release signing and R8. Obfuscation of pack passwords is not a security boundary.
- backend/src/server.js calls simulateOnlineLiveMatch at line 2573 and simulateOnlineMatch at 2598; 056 result table with canonical payload, checksums, signing metadata. NativeOnlineApiClient reportServerResult/reportLive and GameScreens ~6760/7997/8014 consume receipt. No claim that device E2E passed.
- SaveFileCodec ~192–224 validates external .Xsave strict envelope & signature. server.js ~2221 competitive-save is fail-closed; not a completed eligibility feature.
- KeeyXLocale.java fallback id and only id/en; MainActivity chooser uses availableTags. Directive requires en fallback and System Default. FAIL.
- MusicPlaybackService implements audio focus, sleep timer, foreground lifecycle; source presence not device proof. NativeVipFeatureGate requires verified entitlement.
- PHASE401 addendum supersedes older checkpoint assertions. Capacity status pending in addendum is now resolved to isolated CI PASS; device and moderation blockers remain open.

## Remaining release gate
| Gate | Status |
|---|---|
| Native JVM / debug compilation (audit HEAD) | PASS |
| Backend Node and clean PostgreSQL migration (identical backend source) | PASS |
| Isolated capacity workflow (identical backend source except README) | PASS, metrics pending review |
| Device full UI/UX/portrait/landscape/music/gameplay/i18n | NOT TESTED; locale mismatch FAIL |
| Real staging OTP/MFA, recovery drill and two-device E2E | NOT TESTED |
| Competitive save authority and account sanctions/appeal | PARTIAL/critical blocker |
| Anti-tamper/VIP abuse tests, full monitoring/rollback | PARTIAL / NOT TESTED |
| Proven asset rights, validated runtime 3D/performance | NOT TESTED |
| Signed release APK on integrated source, physical device, crash/ANR, final policy/release docs | NOT TESTED |

Historical reports (including older release checklists and handoff) are retained; do not infer present build/production readiness from them. Signed release workflow query did not return usable results in this audit. No new APK, deployment, real-money activity, or branch changes outside documentation target.

## Addendum 26 Desember 2026 — evidence integrasi Final
- [Compare Final vs GPTX](https://github.com/keeyx666/Native-Project/compare/d1cd6485f6f564dc436144c6de6afa8544a5c26b...64cf3af219f9db497e763fad73eeaf0b9ba0dce7): diverged, 971 commit unik Final / 507 unik GPTX; common ancestor 195a0b3f9597fc42624d078f7a3183f65b0fa618.
- Root tree app/backend/.github identik antara audit HEAD 9a14cab623bfe3c35423ff108e2a9b5a0a930c08 dan d1cd6485f6f564dc436144c6de6afa8544a5c26b (dokumen audit baru). Bukti CI lama tetap hanya untuk scope yang diuji.
- Recursive tree metadata Java, res, app tests, backend dibaca lengkap kedua branch; hash comparison bukan regression test. KeeyXLocale.java dibaca pada keduanya: fallback id, pilihan id/en, tidak memenuhi §8.1. T12 FAIL; tidak ada tes runtime baru.
- Pekerjaan saat ini dokumentasi dan inventaris saja; tidak ada source port, APK, CI trigger manual, staging/device test, atau klaim rilis. NOT READY FOR RELEASE.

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

### Verifikasi sebelum port chat
- c93239a672ddfd1fc9b52d1122e2f1b4653585bc Native 51970983095 success. a3a99f695d75e9f17976c83b1ae060a5008dc6ad capacity 51970805665 success.
- c30c68710384121dfd278fa635d893a16640bd83 Native unit-tests 51971243773 success termasuk assembleDebug, Backend 51971243695 node-tests / postgres16-clean-install success.
- Pada c30c6871, PostgreSQL 16 Alpine tanpa jaringan, 57 SQL sesuai urutan migrate.js. Satu akun sintetis: init id, login en tetap id, edit system. backup-db.mjs menghasilkan 191334 bytes, restore-db.mjs ke DB baru mempertahankan system. pg_dump/pg_restore melalui docker exec dengan target tetap DB uji, tanpa --clean. Bukan uji recovery staging, data pengguna, atau scheduler.

### F02 chat • PARTIAL
T04 port selektif KxWorldChatScreen dan NativeWorldChatApiClient, GameScreens Online, resource world_chat ID/EN dan tes cursor. 8/8 tes backend chat lokal PASS. Antrean laporan dan blokir tersedia, uji dua perangkat, sanksi akun serta banding belum lengkap. T05 recovery sintetis lulus, lihat RELEASE_EVIDENCE.

### T07 • GitHub Actions capacity 51971243752
Source c30c68710384121dfd278fa635d893a16640bd83, job 160686426631 success. Log pg_pool_comparison pada 1.000 VU, p95 dalam ms. Kedua konfigurasi lulus seluruh gate di run ini.

| PG_POOL_MAX | Live sync | Mixed | Cloud upload | Cloud download | OTP flow |
|---|---:|---:|---:|---:|---:|
| 10 | 235.9 | 458.0 | 1810.7 | 1056.4 | 1992.6 |
| 20 | 223.5 | 410.3 | 1812.8 | 1051.1 | 1431.5 |

Pool 20 pada 500 VU mencatat 500.35 req/s live (p95 120.6 ms), 500.05 req/s mixed (p95 193.4 ms), keduanya 0 kegagalan. Run sebelumnya 51970805665 sukses agregat tetapi mixed_backend pool 10 pada 1.000 VU gagal gate (p95 809.7 ms, 0 request gagal). Jangan mengartikan satu run sebagai SLO produksi. PostgreSQL lokal runner, email sink dan data sintetis. Belum menguji login dua perangkat atau traffic chat aplikasi nyata. Tidak ada perubahan konfigurasi produksi.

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

### F02–F06 • bukti lanjutan setelah f38c861c

| Sumber | Pemeriksaan | Batas bukti |
|---|---|---|
| e8a29ad8aa6e61d1f0dcf55c3fee22eea4ce8e3e | Native 51972960689, Backend 51972960713 sukses | JVM, assembleDebug, Node, instalasi PostgreSQL 16. Tidak menguji interaksi perangkat. |
| e8a29ad8aa6e61d1f0dcf55c3fee22eea4ce8e3e | [Capacity 51972960738](https://github.com/keeyx666/Native-Project/actions/runs/51972960738), job 160691828383 sukses | Runner terisolasi, 1.000 VU, tanpa pengiriman email nyata. Profil beban tidak menguji laju pengajuan banding. |
| ffc9fdb64db9030cc2119d31cb35d618ff48ac42 | Native 51973302812 dan Backend 51973302824 sukses. Panel lokal dengan jsdom 26 lulus | API tiruan untuk panel. Login admin dengan MFA dan pengujian terpadu dua perangkat tetap perlu staging. |
| 343bd134beab5797aebac1760f7eac5032bc4936 | Native 51973608843 sukses | Pemeriksaan pasangan resource dan placeholder, bukan kualitas terjemahan atau pengujian notifikasi langsung. |

P95 dalam ms pada 1.000 VU dari pg_pool_comparison. Kedua pool lulus. OTP pool 10 hanya 7,9 ms di bawah ambang 3.000 ms. Ukur ulang dalam kondisi staging sebelum menentukan ukuran pool.

| Pool | Live sync | Campuran | Unggah cloud | Unduh cloud | OTP |
|---|---:|---:|---:|---:|---:|
| 10 | 335,8 | 667,0 | 2537,7 | 1418,9 | 2992,1 |
| 20 | 335,5 | 605,2 | 2610,1 | 1407,6 | 2489,2 |

**Tes lokal T04** pada kode backend e8a29ad8. Dua belas tes chat lulus dengan PostgreSQL 16 Alpine tanpa jaringan. Uji terpisah menggunakan 58 migrasi SQL, ruang Indonesia dan empat akun sintetis. Dua laporan dan dua keputusan menghasilkan empat baris audit. Dua tinjauan serentak menghasilkan 200 dan 409. Kegagalan audit memicu rollback. Satu pembatasan tetap aktif setelah pencabutan yang lain.

**Uji staging berikutnya** dengan akun uji dan data sintetis saja. Hentikan penulis lama sebelum 058. Cocokkan batas waktu mute lama dan riwayat baru sebelum membuka akses. Jangan gunakan tabel lama untuk rollback tanpa rekonsiliasi keputusan sesudah migrasi. Pastikan akun lain tidak bisa mengajukan banding atas pembatasan pemain. Operator pemberi sanksi tidak boleh meninjau banding tersebut. Verifikasi operator kedua melalui MFA, riwayat pemain, penolakan kirim saat masih dibatasi dan pemulihan setelah pencabutan terakhir.

**Pemeriksaan paket T13** dari root repositori setelah tersedia manifest yang ditinjau, payload gabungan yang akan dikemas, bukti di direktori terpisah dan APK yang diizinkan untuk diperiksa.

```sh
python3 tools/asset_rights/check_apk.py "$MANIFEST" "$PAYLOAD" "$EVIDENCE" "$APK"
```

Hanya assets/ di APK yang dibandingkan. Resource res/, unduhan eksternal, keabsahan izin, tanda tangan APK dan performa renderer memerlukan pemeriksaan tersendiri. Sembilan tes lokal memakai fixture sintetis. Tidak ada APK rilis yang dibuat atau disahkan.

### F02 T05 • PARTIAL
Wajib menunggu keputusan MFA admin eksplisit sebelum memberikan akses. Perubahan server.js dan admin-mfa.mjs, 4/4 tes admin-mfa lokal lulus. CI PENDING. Uji perangkat MFA owner dan staging belum dilakukan.

### CI integrasi 901b998087063efd2b286f2a953a08d8a5d928e0
- [Native 51973910440](https://github.com/keeyx666/Native-Project/actions/runs/51973910440) job 160694812828 sukses. Log menunjukkan 9 tes asset_rights, testDebugUnitTest dan assembleDebug sukses.
- [Backend 51973910505](https://github.com/keeyx666/Native-Project/actions/runs/51973910505) sukses. Job 160694813190 menjalankan 058 dan empat tes banding, tanpa skip.

### MFA admin e1ab9fa9770ddc7cbf540c6a96548cf3aad2337e
- [Backend 51974114810](https://github.com/keeyx666/Native-Project/actions/runs/51974114810) sukses. Job Node 160695465142 mencatat 299 PASS, 0 FAIL dan 1 SKIP. Tes yang membutuhkan DB dijalankan di job PostgreSQL 16 160695465340 setelah migrasi 058, 4 PASS termasuk pengajuan serentak dan pemisahan peninjau, tanpa skip.
- Keputusan otorisasi menunggu hasil verifikasi MFA yang benar. Tes menggunakan verifier tiruan, termasuk hasil ditolak dan error. Ini tidak membuktikan enrollment atau penggunaan perangkat OTP nyata. Perubahan belum dideploy.

### Capacity e1ab9fa9770ddc7cbf540c6a96548cf3aad2337e • 51974114840
Nilai p95 dalam ms dari pg_pool_comparison, 1.000 VU, semua pemeriksaan lulus.

| Pool | Live sync | Campuran | Unggah cloud | Unduh cloud | OTP |
|---|---:|---:|---:|---:|---:|
| 10 | 295,8 | 565,8 | 2178,3 | 1339,6 | 2425,4 |
| 20 | 270,6 | 550,7 | 2984,9 | 2105,6 | 1903,0 |

P95 unggah pool 20 berjarak 15,1 ms dari batas 3.000 ms. Ukur kembali di staging. Tidak ada perubahan konfigurasi produksi.

### F06 • Fast-track CI • PARTIAL / PENDING
- Audit workflow at source e1ab9fa9770ddc7cbf540c6a96548cf3aad2337e: 52 workflow files; prior source had successful Native run 51974114817, Backend 51974114810 and isolated capacity 51974114840 (workflow conclusions, not a replacement for physical evidence).
- Reuse test-native.yml and test-backend.yml. Native CI ignores checkpoint-only edits and cancels superseded GPTX runs; Gradle dependency cache may write on GPTX. Backend jobs have bounded timeouts, read-only repository token and npm download cache (package.json key; no lockfile, no npm ci). Existing tests and temporary PostgreSQL retained.
- Native debug compilation verifies package com.keey.x and versionName 1.0.0. No signing, APK publication, soundtrack download or production secrets for GPTX. Release workflow explicitly blocked on GPTX pending final gate. Debug APK is not uploaded while asset distribution rights remain unverified.
- Capacity workflow remains existing manual workflow, default 500 VU with 100/300/1000 selectable; checks out the exact run SHA and only runs on GPTX. It is deliberately not triggered on every backend push; rerun it for substantial backend changes before declaring capacity evidence current. No staging/production deployment.
- Every CI job writes its SHA, run URL, job and observed status to Actions Summary and checkpoint artifact (14 days); Native retains existing JVM test report. No bot commits or self-trigger loops. Use final job conclusion to update tracker, retain prior evidence; expired artifact or skipped/cancelled job is not success. Manual dispatch depends on the workflow registration/default-branch trigger; push remains automatic for normal CI. No paid AI.
- Result for updated configuration: PENDING until Actions completes. T14/T15 remain PARTIAL/NOT TESTED as applicable. Physical devices, staging, full feature verification, rights and release approval remain blockers. NOT READY FOR RELEASE.


### KeeyX UI redesign batch • 26 Dec 2026

**Code/test SHA validated by Native CI:** `5598b66009974b416f72eaa5d6f48fef644bfb97`  
**Documentation status:** subsequent commits in this evidence chain only update documentation.  
**Product version:** 1.0.0  
**Release decision:** NOT READY

- Native CI [51980208994](https://github.com/keeyx666/Native-Project/actions/runs/51980208994), head `5598b66009974b416f72eaa5d6f48fef644bfb97`: **SUCCESS**. Job 160714726210 passed native JVM tests, PESDB Release Data Pack tooling tests, `assembleDebug`, debug APK identity (no signing), cloud .Xsave backend validation, server syntax and All Rank leaderboard contracts.
- Backend CI [51980141018](https://github.com/keeyx666/Native-Project/actions/runs/51980141018), head `e0e1aafae9ff6e1023b034db9d3cd9d1ada9d189`: **SUCCESS**. Job 160714474373 passed Node tests. Job 160714473980 passed PostgreSQL 16 clean install, complete migration chain, concurrent chat-appeal schema checks and critical schema contracts. Backend files are unchanged between `e0e1aaf` and current `5598b66`.
- Earlier failed runs on intermediate commits reflected stale assertions: the capacity contract test had assumed the old push trigger/path/default VU, and the splash asset test still required old tagline/slogan strings. Both assertions have been aligned to the intended workflow and current approved KeeyX copy; the later Native and Backend runs above passed.
- The capacity workflow remains opt-in/manual and GPTX-only. The 1,000-VU capacity evidence [51974114840](https://github.com/keeyx666/Native-Project/actions/runs/51974114840) belongs to earlier SHA `e1ab9fa`; no capacity run was performed on this redesign batch.
- The current Native result is a debug build and CI validation only. No signed APK, release APK publication, production deploy or staging deployment was performed by this batch. No asset-rights approval, real-device visual QA, Android 12 runtime/audio/overlay test, 3D deformation test or physical performance/accessibility test is established.
- No production release is approved. Keep release NOT READY until all remaining gates pass.


### World entry cards • code SHA `0f52f936bcb56a2dfcd1c7920d40dd08ab9ebee2`
- Native CI [51980962182](https://github.com/keeyx666/Native-Project/actions/runs/51980962182): **SUCCESS**, head `0f52f936bcb56a2dfcd1c7920d40dd08ab9ebee2`, job 160717077623.
- Passed source hygiene and synthetic asset-rights/fixture checks, native JVM unit tests, PESDB tooling tests, debug APK compilation, debug package/version identity (no release signing), .Xsave validation, backend syntax and All Rank contract tests.
- The three world cards now have distinct blue/cyan/gold visual identity. Existing routing and business logic were preserved.
- This is CI evidence only. No real-device screenshot, signed APK, asset-rights approval, 3D runtime proof, capacity rerun, staging/production deployment or release approval is established.


### Unified volume HUD / shared UI batch • 26 Dec 2026
**Code/test SHA:** `38d2754b4f4de266a48a97a0332d536b3299358e`  
**Native CI:** [51982551225](https://github.com/keeyx666/Native-Project/actions/runs/51982551225) — **SUCCESS**

- Job 160722151560 passed repository/source hygiene, synthetic asset-rights fixtures, native JVM tests, PESDB release-pack tests, `assembleDebug`, debug APK package/version identity (no release signing), cloud .Xsave validation, backend syntax and All Rank contract tests.
- The single floating volume orb expands on short tap to a volume HUD showing a normalized level out of 15 plus the actual device media stream slider. Long press (520ms) opens the existing KxMusicPanelActivity. Drag still repositions the orb. Expanded action is **BUKA PANEL MUSIK**; +/- , mute and close remain available.
- The stale regression assertion requiring the previous horizontal slider/icon UI was updated to test the current meter/gesture behavior. Final CI succeeded after correction.
- Shared design tokens and native selector tone order were refined. Existing audio services, Free/VIP entitlement gates and manual capacity workflow were preserved.
- No physical-device runtime, Android 12 overlay/audio/Bluetooth test, signed release, asset-rights approval, deployment or capacity rerun is established by this batch. Keep release **NOT READY**.
undefinedundefined

## Audio focus / equalizer / volume-overlay follow-up
- Code commit: 158eda5f34ef95ee867002d5a1072b11a8d209df on keeyx-gptx.
- CI evidence: https://github.com/keeyx666/Native-Project/actions/runs/51992666127 — SUCCESS.
- CI passed native JVM unit tests, PESDB tooling, debug APK compilation, package/version identity (com.keey.x / 1.0.0), cloud save backend tests, backend syntax and All Rank leaderboard contracts.
- This is unsigned debug validation only. It does not prove audible DSP output on physical audio hardware or runtime focus behaviour in external video apps.
- Outstanding: Xiaomi Android 12 device run, video focus interruption/return, equalizer audible comparison and actual device effect status, Bluetooth/TWS/headset routing and floating overlay lifecycle. No signed release or deployment.
