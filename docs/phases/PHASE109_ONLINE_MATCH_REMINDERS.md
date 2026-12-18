# Phase 109 — Pengingat Pertandingan & Status Belum Dimainkan

- Dashboard Liga Online kini menghitung total fixture yang sudah dimainkan dan belum dimainkan pada musim aktif.
- Ringkasan jadwal menandai setiap laga sebagai `Selesai` atau `Belum dimainkan`.
- Menambahkan tombol `Ingatkan jadwal berikutnya` untuk mengirim notifikasi lokal atas fixture terdekat yang masih berstatus `scheduled`.
- Target pengingat disimpan lokal per akun/perangkat setelah data fixture berhasil dimuat; pengguna dapat mengirim ulang pengingat melalui tombol.
- Validasi izin Android 13+ dan status notifikasi sistem dilakukan sebelum menyatakan pengingat terkirim.
- Notifikasi jadwal otomatis yang sudah ada kini dilacak per fixture, bukan hanya satu kali per musim.
- Backend tidak menyediakan tanggal/jam kickoff pada fixture saat ini, sehingga fase ini tidak membuat alarm terjadwal dan tidak mengarang waktu pertandingan. Pengingat manual memerlukan aplikasi dibuka dan dashboard diperbarui terlebih dahulu.

## Validasi
- `node --check backend/src/server.js`: lulus.
- `node --test backend/test/online-league-management.test.js`: 7/7 lulus.
- Pemeriksaan keseimbangan delimiter struktur `GameScreens.java`: lulus.
- Build Gradle dan pengujian notifikasi pada perangkat Android tidak dijalankan di lingkungan ini.
