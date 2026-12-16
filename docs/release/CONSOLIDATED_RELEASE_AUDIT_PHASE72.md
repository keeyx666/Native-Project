# KeeyX — Consolidated Release Audit (Phase 72)

Tanggal: 14 Desember 2026

## Tujuan
Menghentikan penambahan fase operasional kecil yang tidak menyelesaikan kesiapan aplikasi utama. Fase ini mengaudit satu source tree yang dikonsolidasikan dan menyiapkan paket sumber beserta workflow build GitHub Actions.

## Hasil pemeriksaan yang benar-benar dijalankan

- Backend Node.js tests: **70/70 lulus** (`npm test`).
- Android source set: tidak ditemukan referensi `WebView`, `BridgeActivity`, atau `JavascriptInterface` di `app/src/main`.
- Android source: 34 file Java.
- Android JVM tests: 15 file test tersedia.
- Android Gradle build: **belum dijalankan**. Lingkungan ini tidak menyediakan executable Gradle, Android SDK, atau `ANDROID_HOME`.
- Backend production: belum terhubung ke database, domain HTTPS, Google OAuth, SMTP, atau merchant payment live.
- Backup/recovery cloud: belum diuji dengan bucket dan database pemulihan produksi.
- Device QA: belum dilakukan.

## Isi paket

- Source Android Java dan Gradle.
- Backend API, migrasi database, admin dashboard, dan operasi backup/recovery.
- Test suite backend dan Android JVM.
- `.github/workflows/build-native.yml` untuk build APK debug.
- `.github/workflows/build-native-update.yml` untuk build release bertanda tangan menggunakan GitHub Secrets.
- Dokumen audit dan konfigurasi.

## Cara build di GitHub

1. Upload seluruh isi ZIP ke repository GitHub, pertahankan struktur folder.
2. Untuk APK debug, buka Actions → **Build KeeyX Native APK** → Run workflow.
3. Untuk APK release/update, siapkan GitHub Secrets `KEYSTORE_BASE64` dan `KEYSTORE_PASSWORD` menggunakan keystore rilis asli yang sama. Alias yang diharapkan workflow adalah `keeyx`.
4. Jalankan Actions → **Build KeeyX Native Update**.
5. Unduh artifact `KeeyX.apk` dari hasil workflow.

Jangan membuat keystore baru untuk update aplikasi yang sudah terpasang. Sertifikat penandatanganan harus cocok dengan APK lama agar update dapat dipasang.

## Keputusan release

**Status: SOURCE PACKAGED — APK/PRODUCTION RELEASE NOT VERIFIED.**

Walaupun source set Android saat ini tidak memakai WebView dan backend test lulus, hasil ini tidak membuktikan seluruh fitur legacy sudah setara, build APK berhasil, backend sudah live, atau update aman dipasang di perangkat. Jangan menyebut aplikasi final/100% siap produksi sebelum:
- Gradle build dan Android unit tests berhasil di CI;
- APK diuji instalasi, upgrade, audio, navigasi, save/load `.Xsave`, transfer, kontrak, keuangan, skuad, editor, liga, dan seluruh alur utama di perangkat;
- fixture save asli diuji round-trip tanpa merusak data;
- endpoint backend dan provider autentikasi/pembayaran dikonfigurasi dan diuji;
- sertifikat APK hasil build cocok dengan APK yang sudah terpasang.

## Batasan penting
ZIP ini adalah satu paket source terintegrasi untuk upload/build, bukan APK final. Tidak ada kredensial produksi atau private signing key yang disertakan.
