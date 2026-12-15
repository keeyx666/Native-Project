# Phase 215 — Pemasang mod PES 2018 (port Android)

Pengaturan → tab "Mod PES".
- Pilih folder tujuan sekali (SAF). Disarankan Android/data/com.pes2018.port/files/patch; bila HP menolak,
  pilih mis. Download/KeeyX-Patch lalu pindahkan subfolder ke patch/ dengan file manager.
- "Pasang mod dari zip": zip dibaca langsung (zip4j lewat /proc/self/fd, tanpa salin; cadangan: salin ke cache).
  Zip ber-password (AES-256/ZipCrypto) didukung: password bawaan build (secret KEEYX_MOD_PASSWORD), bila kosong/salah
  pemain diminta mengetik password.
- `PesMods.java` mengenali isi: folder dengan DpFileList.bin = PATCH LENGKAP (pasang semua, subfolder "1_<nama>");
  folder lain berisi CPK = PILIHAN (pilih 1 per zip, subfolder "5_<nama>", ganti pilihan = timpa).
  File game: *.cpk, DpFileList.bin, file tanpa ekstensi (paket Xbox 360).
- Nama mod dibersihkan: "Modified by NeirGaming" dihapus → "<Nama> · KeeyX".
- Daftar "Terpasang" + tombol Hapus.
- Port membaca tiap subfolder patch/ sebagai satu patch dan menyusun DpFileList sendiri (kapasitas 60 entri).

Secret baru (opsional): KEEYX_MOD_PASSWORD — password zip mod; sudah ditambahkan ke build-native.yml & build-native-update.yml.

## 215b — Intro KeeyX.Corp
- `KxSplash.java`: intro studio ±3,4 detik saat app dibuka (wordmark KeeyX perak + X emas, kilau, ".Corp",
  INTERACTIVE ENTERTAINMENT, bar loading + status, © KeeyX.Corp · versi). Ketuk = lewati. Mode ringan tanpa glow/kilau.
  Dialog Data Pack & laporan crash menunggu intro selesai.
- `res/values-v31/styles.xml`: layar pembuka sistem Android 12+ gelap (tanpa kilatan putih).

## 215c — Statistik laga
- MatchStats.java: penguasaan, tembakan, tepat sasaran, operan+akurasi, rebut bola, penyelamatan, sepak pojok, rating 3-10, Pemain Terbaik.
- Tampil setelah lewati/tonton/main sendiri/tanding lokal (tonton & lewati: statistik sama persis, simulasi deterministik).

## 216a — Tema warna bebas
- Pengaturan → Tema (native): Aksen/Latar/Panel/Teks, roda HSV + kecerahan + HEX + 12 warna cepat, Bawaan/Reset,
  cek kontras (<4.5:1 → tombol Perbaiki), preset bernama (simpan/pakai/hapus), tombol Tema klub (lama). KxTheme.java + ColorWheelView.java.
- Override diterapkan di akhir KxUi (semua tab), status/nav bar ikut BG. Warna tim di layar laga BELUM ikut aksen.
