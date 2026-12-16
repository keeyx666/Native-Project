# KeeyX — Career Save Regression Phase 74

Tanggal: 14 Desember 2026

## Ruang lingkup
Memperkuat regresi format penyimpanan Career Mode sebelum pengujian fitur lain. Tidak mengubah format produksi atau fixture save asli.

## Perubahan
Menambahkan lima tes JVM pada `SaveFileCodecTest`:
1. Import dan ekspor ulang legacy `73ml-save` terkompresi gzip.
2. Memastikan metadata envelope `.Xsave` tetap ada saat dokumen tidak diubah.
3. Menolak format legacy yang tidak dikenal.
4. Menolak input save kosong.
5. Menolak schema bernilai nol.

## Hasil verifikasi
- Backend Node.js: 70/70 lulus pada source tree awal; fase ini tidak mengubah backend.
- Tes Android JVM baru: belum dapat dijalankan di lingkungan ini karena Gradle dan Android SDK tidak tersedia.
- Pemeriksaan statis: file tes ditambahkan ke source tree.
- Tidak ada APK yang dibangun atau diuji pada perangkat.

## Catatan kompatibilitas
`SaveFileCodec` tetap mendukung legacy `73ml-save` dan envelope `keeyx-career-save`. Lima tes tambahan dimaksudkan untuk mendeteksi regresi import/export. Uji fixture save pengguna yang sesungguhnya tetap diperlukan sebelum rilis.

## Status
SOURCE UPDATE ONLY — belum merupakan bukti bahwa semua fitur Career Mode berjalan penuh.
