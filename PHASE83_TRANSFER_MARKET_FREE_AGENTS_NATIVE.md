# Phase 83 — Pasar Transfer & Free Agent Native

## Basis
Dilanjutkan dari proyek Phase 82 yang diunggah pengguna. Layar dibuat dengan komponen Android Java; tidak menambahkan WebView.

## Perubahan
- Layar pasar transfer kini menyediakan pencarian pemain berdasarkan nama/posisi.
- Daftar free agent menampilkan aksi rekrut.
- Pemilihan pemain membuka konfirmasi transaksi dengan ID klub tujuan, biaya transfer, gaji mingguan, dan durasi kontrak.
- Rekrut free agent memakai `signFreeAgent` (tanpa biaya transfer).
- Transfer pemain terikat memakai `commitTransfer`.
- Repository transaksi memperbarui kepemilikan, anggaran dan payroll klub asal/tujuan, kontrak pemain, antrean jendela transfer, serta riwayat transfer dalam satu mutasi dokumen save.
- Layar menampilkan riwayat transfer terbaru dan mengingatkan pengguna mengekspor `.Xsave` agar perubahan tersimpan ke file.

## Batasan
- ID klub tujuan masih dimasukkan manual; pemilih klub visual belum tersedia.
- Negosiasi bertahap/penawaran balik belum diimplementasikan. Validasi tanggal akhir jendela memakai `w2.to` dan `cal.date` berformat ISO; tanggal mulai tidak divalidasi karena tidak ditemukan field pembuka yang dapat dipastikan.
- Penjualan dari klub pengguna dapat dilakukan melalui pencarian pemain dan memilih klub tujuan, tetapi belum ada daftar khusus “pemain klub saya”.
- Perubahan berada di save aktif dalam memori sampai pengguna mengekspor `.Xsave`.

## Validasi
- ZIP sumber Phase 82 lolos `unzip -t` sebelum perubahan.
- Pemeriksaan statis: UI memanggil `searchPlayers`, `listFreeAgents`, `signFreeAgent`, `commitTransfer`, dan `getTransferHistory`.
- Tes repository yang sudah ada mencakup transfer atomik, perubahan kepemilikan/anggaran/payroll/kontrak/riwayat, rekrut free agent, dan penolakan transaksi tanpa dana.
- Build Gradle dan eksekusi tes Android belum dijalankan di lingkungan ini; jalankan workflow GitHub Actions sebelum memasang APK.
