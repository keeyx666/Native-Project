# Phase 127 — Pengaturan Notifikasi Liga Online

## Perubahan
- Menambahkan tombol **Pengaturan notifikasi** pada dashboard Liga Online.
- Menyediakan pilihan terpisah untuk jadwal & hasil pertandingan, transfer pemain, dan kontrak pemain.
- Preferensi disimpan di SharedPreferences dan default setiap kategori adalah aktif agar perilaku pengguna lama tetap sama.
- Kategori nonaktif tidak membuat entri baru di pusat notifikasi dan tidak mengirim notifikasi lokal untuk kategori tersebut.
- Pusat notifikasi juga menyaring entri lama dari kategori yang sedang dinonaktifkan; riwayat tidak dihapus.
- Pengingat pertandingan manual mengikuti preferensi kategori jadwal & hasil.

## Batasan
- Pengaturan berlaku pada notifikasi lokal yang diproses ketika dashboard Liga Online diperbarui.
- Belum ada push notification server saat aplikasi tertutup.
- Belum dilakukan build Gradle atau pengujian pada perangkat Android.
