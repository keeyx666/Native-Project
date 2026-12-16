# Phase 205 — Full native career editor (15 Desember 2026)

Port tab utama KeeyX lama (index.html: home, players, game, money, coach, hist) ke Android Java native.

## Baru
- `NativeCareerRepository` — data karier: nama pemain dari `iml_world_*` (buildWorldIndex + scanNames),
  umur (#46 + `_iml_years`, tabel AGE_TESTED), kesehatan, budget, saldo/atribut pelatih, trofi
  (liga, top skor, empat besar, UCL, UEL), laporan + pembersihan riwayat lama, susunan XI (tukar/taruh/kapten),
  nomor punggung (tukar otomatis bila bentrok), sinkronisasi rekam dunia (nama, posisi, negara, CA/PA, gaji, kontrak).
- `GameData` — tabel nama persis dari editor lama: posisi, 33 nama kemampuan, gaya bermain, 57 skill, 55 negara.
- `CareerScreens` — Beranda (ringkasan klub + aksi cepat), Pemain (cari + 12 urutan), Editor pemain penuh,
  Lapangan XI, Dana, Pelatih, Sejarah & Trofi (+ cadangan otomatis & pulihkan).
- `PitchView` — lapangan XI digambar dengan Canvas (rumus posisi token sama dengan vGame()).
- Timer tidur musik (15–90 menit) di `MusicPlaybackService`.
- Tombol Kembali Android kembali ke layar sebelumnya, bukan keluar aplikasi.
- Nama pemain kini tampil di semua layar lama (skuad, transfer, kontrak) lewat fallback data dunia.

## Perbaikan
- Editor lama menulis kaki dominan terbalik (0=kiri). Editor baru memakai aturan asli: 0=kanan, 1=kiri.

## Uji lokal
- `NativeCareerRepositoryTest` (5 tes) + `NativeSaveRepositoryTest` lulus dengan org.json pengganti lokal.
- Uji ujung-ke-ujung dengan save asli `.Xsave` (dekripsi → edit semua aksi → enkripsi → baca ulang) lulus.
- Backend `native-release-contract` 9/9 lulus.
- Belum ada build APK/uji perangkat dari lingkungan ini (tanpa Android SDK); GitHub Actions melakukan kompilasi pertama.
