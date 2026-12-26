# FEATURE MATRIX — branch/legacy evidence

## Delta audit 27 Desember 2026
- GPTX 272 commits ahead Claude; Final 971 ahead / 635 behind; OTP 565 ahead / 635 behind; PR #58/#59 draft non-mergeable. Tidak ada merge. Exact HEAD di DEVELOPMENT_CHECKPOINT.md.
- T11: playlist backup incremental tanpa ceiling; full persistence/device belum terverifikasi. VolumeService double tap panel != requirement long press. T13: kit selector dan phase 412 source/report ada; izin aset, integrasi runtime dan face animation tetap PARTIAL/NOT VERIFIED. Native compile blocker ditemukan dan fix calon terisolasi, bukan bukti renderer.


Baseline audit 26 Desember 2026 (Asia/Jakarta) | branch `keeyx-gptx` | source HEAD `9a14cab623bfe3c35423ff108e2a9b5a0a930c08` | target 1.0.0.

## Metode
Daftar branch API page 1 (70 hasil, per_page=100). Seluruh root tree dibaca pada SHA tercatat. Simbol = berarti tree hash identik dengan target baseline, ≠ berbeda, — tidak ada; beda hash tidak berarti fitur hilang/lebih baru. Tidak melakukan merge atau cherry-pick. Nama branch hanya inventaris, bukan otorisasi port fitur historis. Referensi baseline hash `2e971e7753825098a739e2c6d371e4abe9aa27a1`, index.html blob `4d4f3bba4e8dcf0dc42d139a5114b9361a3f6b39`; 69/70 branch memiliki baseline identik. Legacy hanya read-only dan awal file diperiksa, bukan seluruh DOM/JS/interaction audit.

| Branch | HEAD | app | backend | baseline | docs | website | .github | tools |
|---|---|---|---|---|---|---|---|---|
| KeeyX-AllRank-Standalone | `18b29c9e12b1c3eee5a839270fe765ae90878e01` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-Claude | `7ccc5b2d13a50e4725b97360a0d439fe6b115b5d` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-Duel | `6df3182b66bd6c52aab6d99dcc2609ed60bb422a` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-Final | `64cf3af219f9db497e763fad73eeaf0b9ba0dce7` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-PES-New | `c49f828d4a64d5e650072b01142f68d2680408c7` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-Portrait-Fix | `372b58241dab7fc65ce7ce5daad9b8c4654c5150` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-Resend-OTP | `f55c31c484cdedec8198f37e307a13b5bbb9b320` | ≠ | ≠ | = | ≠ | ≠ | ≠ | ≠ |
| KeeyX-Resend-OTP-Staging | `352fc7e94660bc690d27bbd58c8197af85f56771` | ≠ | ≠ | = | ≠ | ≠ | ≠ | ≠ |
| KeeyX-UI-Reference-Audit | `d6b4b17e6ed4341490151ec7398f8b97251924c2` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-Update | `04091f605a632cee42451610b0a374b7d71e6b7d` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-World-Chat | `aa4a00610e504a3486625f941de8ce4db7ba4c05` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-World-Chat-APK | `5830a34f12e79316d44b1cd2c4399dbe0c60a654` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| KeeyX-World-Chat-UI-Audit | `500fd5ef005e928017a93b6b4bd5d3ecf1eb7f10` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| audit/equalizer-runtime-status | `664849e85b0679644c9e34bff6e65e0a8a427bd8` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| chatgpt-access-check | `6b98393e6f5085b4ce6a6fcfea0632a2ed92a113` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| ci/postgres16-clean-install-audit | `a9baf95b6104d8ded4203028b7b7e14ee357faf3` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feat/music-floating-notification-bar | `ea0230633f6ec049a33b0c8447b8cd5fe605e584` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/body-v11-asset-downloader | `db55b24496ddc158ab87959437a992ad77ea27d9` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/body-v11-native-integration | `82149380d7eab91afe89de1955f1f56ff804c7f0` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/email-cloud-sync | `25268ff2c6fe9db274deee043743de992ff0ee9f` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/equalizer-on-off-polish | `4a39d80cbf22536d58a7f8bd454131d3fe668a0d` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/manual-wallet-topup | `f91073e7ad361beec52f93a5eb5456bdfbe48239` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/ml-index-ui | `dc9667753a4992938edbf0db25827288a71ad8b2` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/music-artwork-theme-sync | `284d03d3c25d475d513f06677e74729a8274ce6b` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/online-music-branding-audius-provider | `499af7549c87fd2a91fb0febfe7caa3ad6ef760e` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/online-music-keyboard-layout | `1c47cdfde1f45046f9fdbcd14ad7d023af6f74f1` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| feature/pes18-cpk-toc-mapper | `39db73184a902c79ad78aa0693f41b26cdb8ecf6` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/all-rank-gm-entry-atomic | `01c71e390b42002a2a15a0c966c8da07f6a83613` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/ci-native-build-mainline | `237082c9516d6d8ac5276714f4f214dd112eab94` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/equalizer-bass-live-apply | `b103cf31f79a4a3a5e7c69a497bcc6f867fb025f` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/equalizer-status-feedback | `fdf46b81535cefe251a339b018d5663d7b563e5d` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/matchmaking-gm-settlement | `c057fb87e59bcc1108c65fe604a41f1519ecce55` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/music-animation-pause-sync | `ac4ed885a927d4ffd8b72f410fb6a4b4a18aad5e` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/music-capsule-mainline | `21c2c2f30a6854197f964bbfdf5747f99c71b905` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/music-eq-dialog-layout-sync | `34816990ab4afe18ad20a1bd4fa67f7181578a0c` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/music-output-status-eq-audit | `b09420d24e2a8d91c2d2373f50f5cce6bc60af9b` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/music-overlay-cassette-sync | `41b304f6e8cb0e025fe8105f859bba30a4228a8d` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/music-panel-keyboard-rotation-sync | `6437e14c97d78162da16c3c9a1e18a92ae79b1f0` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/music-volume-artwork-accent | `7dc6c171c73ecba087585200cf3887b3cab504c2` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/music-volume-system-sync | `34b2dd04759f7d3d7a883afa0045aa7750d42712` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/native-squad-drag-autoscroll | `60fc2baa4678da7cdc45e56603059bd9553bdc36` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/nonvip-soundtrack-resume | `f49c84be8a2be47c5944488758ae2b881509db29` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/online-league-rollover-schedule | `d11fed5f97c8e9c0384df16543aa92d5ab2da28c` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/online-league-wib-kickoff-slots | `84e5c63b69b62c1d8d058399d62af900b623a2cd` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/player-rating-season-archive | `2bf2bc981abefb72b0a7e3dde9074037b660bdf7` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/player-rating-season-archive-mainline | `e0ccb5efccc055c8bf5015e2ad4baad2d703285f` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| fix/xsave-passwordless-strict-import | `7647d25d02b1a87eb49bc3fce2842a24de187682` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| integrate/android12-eq-dialog-64e7e3d | `16e898c15a8fba64b660c737815179bf6d807a78` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| integrate/music-equalizer-status-mainline | `81e47461e77a1bfcd2292cc5ba0c62017d36f3f4` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| integration/phase350-pes18-branch-consolidation | `5aac057287e73abbfff15eb3f99a1b50e7dea108` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| integration/phase351-native-equalizer | `249f1a027e9c3d30e75ad5fe7fafdc5b8055ccf4` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| integration/phase352-keeyx-online-music-foundation | `b263379dc1a43676355b28050d2f61db43c3f256` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| integration/phase353-feature-consolidation | `e05822197b11e5eb086232fecb4460ef94c7a9ef` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| keeyx-gptx | `9a14cab623bfe3c35423ff108e2a9b5a0a930c08` | = | = | = | = | = | = | = |
| main | `84d3deae6e61b11175dd5f69ff459522d2acbf3c` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase335-body-v11-arm-skinning-gate | `0d0b72e936a074d2c16c33e70b6fdd36acf8515d` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase338-body-v11-arm-revalidation | `26050aa9685ddb042880dc119e80e04a2793fe87` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase339-pes-render-parent-semantics | `ec98364165acf7a879b43c9e8cabcacad9804e9d` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase340-pes21-body-skl-exact-match | `68767c8d8442b14ec739f1397368da7de124da3a` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase341-arm-fmdl-pes21-bind-position-crosswalk | `897bb764239de10e3d2e6e8c3c922163e3ed9b94` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase342-fmdl-position-field-semantics-correction | `6d3345dc43db13094f1d33a03baf1615bedf5d36` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase343-arm-fmdl-pes21-template-bind-source | `ed3260edd4bbc2fdcb3d89d708f50d8edfc86333` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase344-pes21-arm-renderparent-diagnostic-glb | `370ed685acd5feae2175b8f5641b0eec6dbcfe8e` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase345-skin-helper-parent-vs-fold-audit | `f27c30b617f7f096b2c20a53d3596344dccc2584` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase346-body-v11-fmdl-skin-helper-cross-package-survey | `f91261ac0a326c29b6e79e2427a7a448319f39d3` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase348-merged-renderparent-diagnostic-candidate | `d9d6f9e006b8fc88d121169690161324ba4dc11f` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase349-arm-animation-rig-weight-map | `11f13c69af0aeb70edac10c9c855d07d6125da16` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| phase355-native-3d-engine-baseline | `9248291278a44a457af30c5190502d5d334fdbc7` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |
| rapikan-repo | `cfbbc84a8b4582477745495f3d0b95a6eaebb681` | ≠ | ≠ | ≠ | ≠ | — | ≠ | — |
| ui/ml-header-logo-video-reference | `2d6e160838143d5c00732364f2dc0a4bb9b48bab` | ≠ | ≠ | = | ≠ | — | ≠ | ≠ |

## Perbandingan granular (10 branch utama)
Blob SHA untuk file app Java, strings.xml, build.gradle dan backend src/test/migrations dibandingkan langsung tanpa menyalin isi. Urutan angka: identik / berbeda pada path sama / hanya di branch sumber / hanya di target. Target app 378 file, backend 124 file dalam scope filter. Ini bukan hitungan fitur atau commit ahead/behind.

| Branch sumber | App | Backend |
|---|---|---|
| KeeyX-Update | 291 / 64 / 8 / 23 | 91 / 8 / 0 / 25 |
| KeeyX-Claude | 355 / 10 / 0 / 13 | 91 / 8 / 0 / 25 |
| KeeyX-Final | 287 / 72 / 14 / 19 | 91 / 8 / 0 / 25 |
| KeeyX-Resend-OTP-Staging | 285 / 69 / 15 / 24 | 111 / 5 / 0 / 8 |
| KeeyX-World-Chat | 285 / 68 / 10 / 25 | 94 / 8 / 0 / 22 |
| KeeyX-AllRank-Standalone | 118 / 137 / 8 / 123 | 69 / 16 / 0 / 39 |
| KeeyX-Portrait-Fix | 281 / 72 / 14 / 25 | 96 / 7 / 0 / 21 |
| KeeyX-UI-Reference-Audit | 281 / 72 / 14 / 25 | 96 / 7 / 0 / 21 |
| KeeyX-Resend-OTP | 284 / 70 / 15 / 24 | 100 / 9 / 0 / 15 |
| main | 121 / 128 / 8 / 129 | 67 / 13 / 0 / 44 |

KeeyX-Claude paling dekat untuk app dari sampel (355 identik, 10 beda, 13 target-only), Staging paling dekat untuk backend (111 identik, 5 beda, 8 target-only). Jangan overwrite seluruh app/backend. Review file path berbeda, terutama GameScreens, NativeOnlineApiClient, MainActivity, KeeyXLocale, MusicPlaybackService, ThemeManager, server.js, cloud-career-saves sesuai branch. Source produksi OTP hanya pembanding.

## Feature parity (bukti target, bukan klaim perangkat)

| Domain | Bukti target | Perbandingan/keputusan |
|---|---|---|
| Native shell / tiga dunia | GameScreens.java:463–467, 6414+; MainActivity, KxTheme | Ada di source; legacy index + UI reference, Update/Final/Portrait/Claude beda app. Visual dan interaksi NOT TESTED. |
| Offline career / save | NativeCareerRepository, LocalMatch, MatchEngine, SaveFileCodec strict readXsave, autosave tests | Ada; bandingkan history Update/Final dan baseline fungsi sah; jangan kembali ke .imlsave. |
| X League / X Majesty | GameScreens + NativeOnlineApiClient.reportServerResult; backend online engines + migration 056 | Source dan CI ada; compare branch roster/league/standalone secara selektif. Simulasi-only, poin kompetitif; tidak ada taruhan. |
| Cloud/auth/backend | backend/README.md, cloud-career-saves tests, migrations 051–056, native coordinator | Staging 111 backend blob sama; backend CI PASS, inbox/recovery E2E belum. |
| Chat/moderation | server.js chatReport/chatBlock, global-chat.test | World-Chat sebagai pembanding; PHASE401 sanctions + appeal belum. |
| VIP, musik, tema | NativeVipFeatureGate, MusicPlaybackService, KxMusicPanelActivity, KxMusicOverlay, ThemeManager | Periksa file yang berbeda pada Update/Final dan fix musik, bukan restore floating mini bar; device belum. |
| Bahasa | KeeyXLocale, values/strings.xml + values-id/strings.xml | FAIL directive: fallback id, pilihan id/en saja; jangan klaim full bilingual. |
| Aset/3D | app/build.gradle Filament/gltfio, DataPackManager; tooling test PASS | Keberadaan file bukan bukti izin atau runtime integrasi. Hanya original/berizin, tidak menyalin aset pihak ketiga. |
| Build/operasional | app/build.gradle 1.0.0, signing eksternal/R8, CI native+backend+capacity | Debug compile PASS, signed release gate belum dibuktikan pada HEAD ini. |

## Batas coverage
Semua branch dibandingkan pada root; per-file pada 10 branch, selected source target dibaca. Belum compare semantik semua file berbeda atau seluruh legacy UI. Tandai file berbeda sebagai kandidat review, bukan otomatis backlog migrasi; kesamaan file tidak membuktikan fitur runtime. Tidak ada audit teknis untuk mengaktifkan fitur taruhan atau mengambil aset tanpa izin.

## Addendum: Final → GPTX, inventaris fokus
Source Final `64cf3af219f9db497e763fad73eeaf0b9ba0dce7`; target `d1cd6485f6f564dc436144c6de6afa8544a5c26b`. Tree app/backend/.github target identik dengan audit HEAD. Recursive tree yang tidak terpotong (identik / berbeda / Final-only / GPTX-only): Java 166/50/7/8; resources 3/12/0/1; app tests 120/13/8/11; backend seluruh blob 108/13/0/29. Scope berbeda dari tabel historis di atas.

| Kandidat | Keputusan awal | Bukti/batas |
|---|---|---|
| File identik | IDENTICAL | Tidak perlu port ulang; bukan bukti runtime. |
| AudioOutputDevicePolicy, MusicAudioFocusPolicy, MusicOverlayLayoutPolicy, OverlayLayoutBoundsPolicy, ViewportOrientationPolicy, ViewportResizePolicy, KxDesignSystem, KxMlLineupCompare | KEEP GPTX | Target-only; pertahankan tes GPTX terkait. |
| Online result engine, result keyring, global chat, cloud migration 046–056 | KEEP GPTX | Tree backend GPTX memuat 29 file target-only; tidak mengganti backend utuh. |
| KeeyXLocale.java | FIX | Kedua implementation normalizeTag dan availableTags setara secara perilaku (fallback id, id/en saja); berbeda komentar, port tidak menyelesaikan T12. |
| CareerScreens, GameScreens, MainActivity, KxMasterLeague, KxMlPages, KxUi, ThemeManager, audio/panel/overlay | REVIEW | 50 Java berbeda; belum ada penilaian semantik per-file. |
| 7 Java Final-only terkait material/asset UI/catalog | BLOCKED/REVIEW | Perlu pemisahan renderer independen dari materi pihak ketiga dan bukti hak. Tidak memindahkan aset atau mengaktifkan alur pengambilan aset yang dilindungi. |

Lihat §25 directive untuk gate F01–F06. Tidak ada port source atau perubahan runtime pada addendum ini.

### F01 • 8de5e4c9 vs Final 64cf3af2
git diff d1cd6485..8de5e4c9 hanya lima dokumen. Inventaris sebelumnya tetap berlaku.
- KEEP GPTX MusicPlaybackService (observer external media, penanganan kehilangan focus), ThemeManager (delta palet visual bukan perbaikan bug terverifikasi). Pertahankan policy viewport/audio target.
- FIX KeeyXLocale dan konsumen. Indeks biner picker tidak sesuai tiga pilihan. Pisahkan preferensi dari bahasa efektif.
- BLOCKED BodyMaterialAsset/Catalog, KxBodyAssetsScreen, KxBodyV11AssetDownloader, Pes18BootCatalogRepository/KitMaterialSelector/TeamFlagPack. Integrasi katalog/material membutuhkan izin, bukan renderer mandiri.
- KEEP GPTX KxMlPages/KxMasterLeague (useLandscapeColumns), CareerScreens (ukuran konten setelah chrome), LiveOnlineMatch (13 cadangan, hasil server). FIX daftar lokal F03. Tunda quick actions GameShell dan landing GameScreens sampai ada bukti visual.
- PORT TERPILIH World Chat aa4a0061 / UI-Audit 500fd5ef, blob identik 199e7cec dan 2dbfada7. Endpoint GPTX messages, reports, blocks dan room global/indonesia kompatibel. Adaptasi ke GameScreens, resource ID/EN, draft per ruang, batas cursor, polling foreground, batas tampilan. Legacy hybrid tidak dimuat ke runtime.

### F01 • keputusan lanjutan untuk delta Final 64cf3af2 → baseline d1cd6485
Keputusan berikut berlaku pada kelompok perubahan yang dibandingkan. KEEP tidak berarti sudah lulus E2E.

| Kelompok | Keputusan dan alasan |
|---|---|
| KxAccount, KxLoginGate, NativeEmailOtpApiClient, NativeOnlineApiClient | KEEP GPTX. Pertahankan penanganan error OTP, sesi dan kontrak server saat mengintegrasikan sinkronisasi preferensi. |
| backend .env.example, Dockerfile, admin, 007, migrate, server, cloud-career-saves, online-league-management, online-match dan tes | KEEP GPTX. Docker target memuat ops/admin dan menjalankan migrasi. Pertahankan batas tahunan 007/054/055, keyring, CAS dan kode liga. Migrasi baru 057 aditif. |
| KxMlEntry, KxMlTransfer/Detail/More, NativeCareerRepository, LiveMatchSim, PlayerNames | KEEP GPTX. Lebar kolom mengikuti ruang tersedia (detail 880dp). Kapitalisasi otomatis Final bisa mengubah ejaan, inisial dan akronim yang ditampilkan. Pertahankan nama sumber. |
| KxUi, KxPanels, KxDialog, KxToast, KxSplash, NativeModeSelector, MainActivity, GameShell, GameScreens, styles, icon, strings, Lang | KEEP GPTX kecuali FIX locale dan port chat di atas. Pertahankan viewport, resources dan kamus. BLOCKED untuk perombakan visual Final tanpa pembandingan layar pada perangkat. |
| EqPresets, ExternalMediaSessionListener, KxAudioOut, KxMusicBubble/ModelView/Overlay/PanelActivity, MusicEqualizer, MusicPanelLayoutPolicy, VolumeService | KEEP GPTX. Interpolasi gain sesuai pusat band dan kebijakan output/focus terhubung. Jangan mengganti dengan hitung rata-rata lama atau memunculkan mini bar. |
| FilamentMatchSceneView, ClubCrests, KxGlbViewerActivity, KxPlayerAppearancePreview, NativePlayerEditorRepository, ReleaseAssetManager, LiveMatchView, PlayMatchView, MatchReplayDialog | KEEP GPTX untuk runtime. BLOCKED untuk perubahan terkait material, data retail, crest, model dan preview Final sampai hak distribusi dan pemisahan renderer dapat diperiksa. |
| Tes dan fixture Final | KEEP GPTX untuk kontrak aktif. BLOCKED untuk fixture material terkait izin. Tes format nama Final di luar cakupan karena aturan casing tidak diambil. |

### Delta setelah f38c861c
- FIX T04. Pertahankan Global/Indonesia dan jalur report/block. Gunakan ledger 058 untuk durasi per laporan, banding oleh pemilik, tinjauan operator lain dan riwayat. Tidak memberikan akses ke identitas pelapor lewat respons pemain. Cakupan sanksi hanya chat.
- FIX T09. MatchDay memeriksa pasangan kandang/tandang terarah. NewCareerTest mencakup musim penuh offline, arsip dan pembukaan musim kedua dengan simulasi otomatis.
- FIX T11/T12. Mode putar, status media dan sejumlah label formasi/save memakai resource Android. Nama lagu dan artis dari metadata tidak diterjemahkan.
- BLOCKED T13. Belum ada bukti izin per berkas untuk keseluruhan payload. Validator paket bukan bukti izin atau penilaian legal.


## UI redesign addendum • 26 Dec 2026 • code/test HEAD validated `5598b66009974b416f72eaa5d6f48fef644bfb97` • subsequent commits are documentation/evidence-only

| Area | Current implementation evidence | Status / remaining work |
|---|---|---|
| Product identity | KeeyX wordmark only in the visible selector; approved slogan/tagline applied to splash, login, world selector, shell and dashboard. | Source copy aligned; screen-by-screen device visual audit remains. |
| Shared theme | Existing `KxDesignSystem`, `KxUi`, `ThemeManager`, portrait/landscape `GameShell`. | Foundation retained. Audit VIP theme hues to ensure no default purple and verify contrast on device. |
| Dashboard spotlight | `GameScreens.featuredPlayerHero()` uses active squad, internal card IDs, existing provider/PESDB mapping and PlayerPhotoView fallback. | Initial three-player row implemented; tap reorders focus. Not an auto-rotating hero or a 3D model. Portrait crop, spacing and landscape presentation need device QA. |
| Three world entry | Independent X LEGACY / X LEAGUE / X MAJESTY routes retained; dashboard now uses mode-specific native cards with blue, cyan and gold accents, preserving existing handlers. | Entry-card treatment implemented and Native CI passed; full page polish, portrait/landscape device QA and interaction review remain open. |
| Login / splash | Copy aligned in `KxLoginGate` and `KxSplash`. | Only brand copy/identity changes in this batch; form states, OTP loading/error/recovery and visual QA remain. |
| Music / floating | Existing `VolumeService`, `KxMusicOverlay`, `KxMusicBubble`, `KxMusicPanelActivity` kept intact. | No service removed. One-visible-control coordination partially exists; exact outside-app Open/Power contract and shared panel actions still need a focused audit and Android 12 regression. |
| 3D / PES | Existing Filament and photo mapping source retained. | 3D is not used in the new hero. Runtime linkage, deformation, rights and physical-device checks remain NOT TESTED/BLOCKED. |
| CI evidence | Native 51980208994 SUCCESS at code/test SHA 5598b660; Backend 51980141018 SUCCESS at parent e0e1aafa with backend paths unchanged in current HEAD. | CI source checks pass; this is not device or signed-release evidence. |

Capacity workflow remains intentionally manual and scoped to `keeyx-gptx`. Previous 1,000-VU success `51974114840` is tied to `e1ab9fa`, not this redesign HEAD.


## Follow-up: common UI + combined audio/volume HUD • code/test SHA `38d2754b4f4de266a48a97a0332d536b3299358e`

| Area | Implementation | Validation / remaining |
|---|---|---|
| Floating control ownership | One orb is owned by VolumeService when enabled; KxMusicBubble remains hidden during that ownership. | Existing owner gating retained. Physical lifecycle/permission-revocation QA remains. |
| Volume HUD | Normalized numeric 0–15, device-specific stream slider, decrement/increment, mute, music-panel action and close. | Pure scale tests plus full JVM suite passed in Native CI 51982551225. Actual device hardware-volume steps need device verification. |
| Gestures | Tap expands HUD; 520ms hold opens standalone music Activity; drag cancels pending long-press and moves/docks. | Static audit plus Native CI passed. Touch feel, TalkBack and Android 12 runtime need device QA. |
| Music panel | Reuses existing KxMusicPanelActivity/KxMusicOverlay; no replacement playback engine. | Existing player/lifecycle contracts pass CI; Android 12 audio focus, Bluetooth/TWS and background lifecycle need real-device QA. |
| Shared UI tokens | Page gutters 16/24dp, control/input min-height 48dp, radius 16/12dp, common surfaces and compact action cards. | Source tests/build pass; screen-by-screen screenshot review remains. |
| Three worlds | X LEGACY blue, X LEAGUE cyan, X MAJESTY gold in native selector. | No default purple; device contrast/crop QA remains. |

Release remains NOT READY. No signed APK, rollout or production deployment.


## Responsive UI follow-up • code/test SHA `0c29d0f8d6ef0f9f33d6068ffd1c46eae026efb0`

| Area | Implementation | Validation / remaining |
|---|---|---|
| Dashboard grids | Measured content width/density controls summary, action and player-stat columns; narrow portrait cards no longer compress into two columns. | Breakpoint unit tests + Native CI 51985107148 SUCCESS. Physical screenshot review remains open. |
| Shared data tables | Optional landscape-only columns appear only when the usable viewport is wide enough. | Source regression + Native CI passed. Real-device visual overflow audit remains open. |
| Career editor forms | Landscape columns use the shared usable-width breakpoint; narrow landscape remains stacked. | Source regression + Native CI passed. Touch/keyboard/IME QA remains open. |
| X LEGACY standings | Fixed side panel is shown beside the table only at 900dp; otherwise table scrolls horizontally and matchday content stacks below. | Dedicated policy tests + Native CI passed; device verification remains open. |
| X LEGACY dashboard | Main/side split requires 760dp; stat tiles use two columns on phone landscape. | Dedicated policy tests + Native CI passed; screenshot QA remains open. |

**Evidence:** code/test SHA `0c29d0f8d6ef0f9f33d6068ffd1c46eae026efb0`, Native CI [51985107148](https://github.com/keeyx666/Native-Project/actions/runs/51985107148) — **SUCCESS**.

This does not establish physical-device QA, Filament 3D runtime, asset-rights approval, signed release or deployment. Release remains **NOT READY**.


## Responsive Master League panel follow-up • code/test SHA `7cd04268cd81b1b8d43ec58246bbd583b25f72cc`

| Area | Layout threshold | Behavior below threshold |
|---|---:|---|
| Calendar + selected match | 640dp | Match summary below calendar |
| Results list + scoreboard | 600dp | Results list and scoreboard stacked |
| Squad pitch + substitutes | 680dp | Pitch, squad information and substitutes stacked |

Dedicated policy/source regression tests pass in Native CI [51985690517](https://github.com/keeyx666/Native-Project/actions/runs/51985690517) at code/test SHA `7cd04268cd81b1b8d43ec58246bbd583b25f72cc`.

No physical-device QA, signed release or deployment is established by this evidence. Release remains **NOT READY**.


### Audio focus / equalizer / overlay notification follow-up • code SHA `fa7cc2b538c3902e1afabe5b332eaf89235a53d3`
| Area | Implementation update | Validation boundary |
|---|---|---|
| External audio focus | No eager focus reacquire after focus loss. Automatic resume requires a media session observed active and later idle after debounce; disconnect fails closed. | Native CI pending; external apps without a media session rely on Android transient focus callbacks or explicit Play. Device verification required. |
| Equalizer | Android Equalizer, BassBoost and LoudnessEnhancer remain attached to the active MediaPlayer audio session; band/gain and enable state are read back. | Source change only until device reports actual DSP control and audible effect. |
| Floating controls notification | VolumeService no longer runs as special-use FGS; ID 74 notification removed. Music MediaSession notification ID 41 retained. | Normal overlay service may be reclaimed while no playback FGS is active; MainActivity restores on next foreground launch. Android 12 QA required. |


### Audio follow-up validation • final code commit 158eda5f34ef95ee867002d5a1072b11a8d209df
- Native CI run https://github.com/keeyx666/Native-Project/actions/runs/51992666127: SUCCESS for JVM unit tests, PESDB tooling, debug APK compilation/identity, cloud save backend, backend syntax and All Rank leaderboard contracts.
- First run #4196 caught a stale assertion for the retired /15 HUD and old volume panel; the assertion was updated to match the visual-only volume meter and the final run passed.
- Hardware validation is still outstanding; no audible-EQ or Android 12 overlay/focus claim is made until tested on device.
