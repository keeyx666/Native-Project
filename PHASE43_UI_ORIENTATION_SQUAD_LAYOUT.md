# KeeyX Phase 43 — UI Orientation & Squad Layout

## Perubahan source
- Tombol rotasi orientasi kini ditampilkan pada header di potret maupun lanskap.
- Deskripsi aksesibilitas tombol berubah sesuai orientasi tujuan.
- Lapangan skuad potret diubah dari rasio tinggi/lebar 1.42 menjadi 1.08 agar daftar cadangan lebih mudah dijangkau.
- Rasio lanskap tetap 1.12.
- Preferensi orientasi tersimpan dan mekanisme `toggleOrientation()` yang sudah ada tetap digunakan.

## Batas validasi
- Source Java diubah dan ZIP proyek dibuat.
- Belum dibangun APK dan belum diuji pada Xiaomi M2007J20CG Android 12.
- Belum ada klaim bahwa semua bug UI sudah selesai. Perlu uji runtime untuk memastikan header muat pada lebar perangkat dan semua halaman bekerja di dua orientasi.
