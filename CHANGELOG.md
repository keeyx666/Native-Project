# Changelog KeeyX

## 1.0.0 Beta — beta test (build 10003)
Versi final tetap 1.0.0; label "Beta" dimatikan saat rilis final (KEEYX_BETA=false).
- Data Pack: tombol **Impor file** (pilih .zip/.rar yang sudah ada di HP), juga di pop-up awal komentator.
- Editor › Formasi baru: geser titik pemain di papan (preset, ofensif/defensif), tahan untuk isi angka, Urungkan;
  susunan starter/cadangan/kapten dalam satu daftar. Perubahan ditulis ke save lewat repositori karier
  (editor lama bisa kehilangan perubahan karena baris skuad tersimpan sebagai teks).
- Semua dialog bergaya KeeyX (kartu gelap membulat, tombol warna aksen, tanpa huruf kapital semua).
- Layar Pemain, editor pemain, Riwayat, Pelatih, dan Dana memakai warna, judul, kartu, dan tombol yang sama
  dengan layar lain, termasuk tema warna pilihan; teksnya ikut bahasa HP.
- Tema: pilihan Warna klub langsung di tab Tema (tombol "Tema klub (lama)" dihapus).
- Kroscek: latar dialog dipasang sebelum tampil (menu grid tetap transparan), tombol dialog langsung bergaya
  (tanpa kedip); terjemahan bentrok "Otomatis"/"Sepak pojok" dibereskan (tendangan sudut di laga kini
  "Tendangan sudut"); 35 terjemahan Inggris yang kurang ditambahkan; kode gaya tim berupa angka tidak lagi
  tampil di Formasi. Diuji pada save uji: 2 preset × 11 titik (X 3–43, Y 16–88) dan edit tersimpan ke save.
© 2026 KeeyX.Corp

### Fitur
- **Mode karier lengkap**: Beranda, Klub (skuad, pemain, kontrak, penghargaan, taktik), Transfer, Perkembangan
  (catatan, akademi, latihan), Keuangan, Pelatih, Musim (klasemen, jadwal, statistik, liga lain, Eropa), Editor.
- **Laga**: Lewati (mesin deterministik), Tonton (laga 2D + selebrasi gol), Main sendiri (stik sentuh / gamepad),
  laporan statistik & rating pemain, Pemain Terbaik.
- **Taktik & manajer**: 6 formasi, 5 gaya main, bonus coaching, stamina, rencana pergantian (maks 5),
  manajer di pinggir lapangan.
- **Tanding lokal**: 2 HP satu Wi-Fi/hotspot, taktik ikut, hasil diverifikasi identik di kedua HP.
- **Editor pemain** + impor data pemain dari pesdb; editor pelatih, dana klub, kontrak.
- **Mod PES 2018 (port Android)**: pasang patch lengkap & pilihan (manajer, ruang pers, scoreboard) dari zip,
  zip ber-password didukung.
- **Data Pack & komentator**: unduh 1 tombol, 2 tautan (utama + cadangan), lanjut unduhan.
- **VIP offline** dengan kode VIP.
- **Pemutar musik** latar + equalizer.
- **Tampilan**: UI mengikuti desain asli KeeyX, potret & lanskap (tombol), tema warna bebas + preset,
  font & bahasa ikut sistem HP (ID/EN), intro KeeyX.Corp, layar "Yang baru".
- **Kinerja**: 3 tingkat kualitas otomatis, frame rate ikut layar atau pilihan, mode HP kentang.
- **Keamanan save**: .Xsave terenkripsi, pengaman versi (mode lihat saja untuk format asing), cadangan & autosave,
  penanda integritas (save simulasi tidak layak kompetitif).

### Performa penuh (bawaan semua HP)
- Kualitas dikunci Tinggi, refresh rate maksimal layar (mis. 120 Hz di POCO X3 NFC), tanpa penurunan otomatis.
- Layar tetap menyala selama laga; aplikasi ditandai kategori game (dikenali mode game HP).
- Mode Otomatis & Hemat tetap bisa dipilih di Pengaturan › Tampilan.

### Diperbaiki menjelang rilis
- Error kompilasi di Editor Pemain (`CareerScreens.text` menerima ukuran huruf pecahan).
- Kerangka UI (header, navigasi bawah) disamakan dengan desain asli (index.html).
- Tombol musik melayang tidak lagi menutupi navigasi bawah.
- Subjudul header dobel ("KeeyX · SAVE EDITOR") dihapus.
- Data Pack: celah kosong & panduan yang tidak sesuai dihapus; cegah unduhan dobel.
- Teks penjelasan yang tidak perlu dihapus/diringkas di seluruh aplikasi; catatan teknis tidak lagi tampil.
- Tab Akun & Wallet (butuh server, belum aktif) disembunyikan; VIP tetap lewat kode offline.
- Main sendiri: formasi, gaya main, bonus coaching, stamina (bar di bawah pemainmu) & pergantian ikut berlaku.

### Diketahui / belum
- Belum diuji menyeluruh di perangkat fisik; lihat RELEASE_CHECKLIST_1.0.0.md.
