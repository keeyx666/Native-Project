# KeeyX — Core Feature CI Gate (Phase 73)

Tanggal: 14 Desember 2026

## Perubahan
- Menambahkan lima kontrak regresi untuk menjaga keberadaan modul Android Native inti, entry point layar utama, identitas aplikasi, dan larangan WebView pada source set Android.
- Workflow build debug dan release kini menjalankan `npm test` untuk backend serta `gradle testDebugUnitTest` sebelum membuat APK.
- Mempertahankan package ID `com.keey.x`, minSdk 26, dan targetSdk 35.

## Hasil pengujian
- Backend test suite: **75/75 lulus**.
- Lima tes baru merupakan source-contract/CI guard; tes ini menjaga struktur dan konfigurasi, bukan membuktikan seluruh perilaku UI.
- Gradle Android unit tests belum dijalankan di lingkungan ini karena Gradle/Android SDK tidak tersedia. Workflow GitHub akan menjalankannya pada runner yang memiliki toolchain.

## Status fitur inti dari inspeksi source
| Area | Status source | Batas verifikasi |
|---|---|---|
| Save `.Xsave` dan kompatibilitas legacy | Codec/repository tersedia | Perlu round-trip fixture save asli di perangkat sebelum rilis |
| Transfer/free agent | Repository dan layar tersedia | Perlu uji alur lengkap dan validasi data save |
| Kontrak/gaji | Repository dan layar tersedia | Perlu uji transaksi end-to-end |
| Keuangan klub | Repository dan ringkasan layar tersedia | Perlu uji mutasi ledger dan konsistensi saldo |
| Skuad/formasi | Repository dan layar tersedia | Perlu uji perubahan formasi di perangkat |
| Klub/liga | Repository dan layar tersedia | Perlu uji musim/fixture dan data sumber |
| Editor pemain | Repository tersedia | Cakupan layar dan persistensi perlu regresi |
| Musik native | Service tersedia | Popup mengambang dan kesetaraan audio belum tuntas |
| Login/VIP/pembayaran | Client/backend foundation tersedia | Belum aktif tanpa endpoint dan kredensial produksi |

## Batasan rilis
Paket ini bukan APK final. Tidak ada klaim seluruh fitur lama sudah setara atau backend produksi sudah aktif. APK harus dibangun di GitHub Actions, lalu diuji pada perangkat nyata. Gunakan keystore rilis lama yang sama untuk update; jangan mengganti identitas signing.
