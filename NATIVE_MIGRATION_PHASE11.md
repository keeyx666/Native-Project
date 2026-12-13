# KeeyX Native Migration — Phase 11 (Tema klub)

## Yang dipindahkan dari baseline
- `ThemeManager.java`: port Java dari `applyTheme`, `clubTheme`, `hexHSL`, dan `thPick` di `baseline/legacy-hybrid/index.html`.
- `ThemeData.java`: tabel `CLUB_COL` (146 klub), `CLUB_ACC` dan `CLUB_EXTRA` dari baseline.
- `MainActivity`: warna layar (latar, kartu, teks, aksen, garis, status bar, navigation bar) kini mengikuti tema; ada layar **Tema & Warna Klub Native**.

## Perilaku
- Klub aktif = `summary.team` dari save (sama dengan baseline). Jika belum ada save, dipakai klub terakhir yang diingat; jika belum ada, tampilan bawaan KeeyX native.
- Warna otomatis, warna pilihan per klub (disimpan di SharedPreferences dengan kunci `kx_thc`, format JSON `{idKlub: "#rrggbb"}` seperti baseline), fallback abu-abu, dan aksen persis klub 108 dipertahankan.
- Tombol memakai teks gelap/terang otomatis sesuai kecerahan warna aksen.

## Verifikasi
- Rumus `applyTheme` asli dari `index.html` dijalankan di Node dan dibandingkan dengan `ThemeManager` untuk 148 ID klub x 4 kondisi pilihan (592 kombinasi, 13 warna tiap kombinasi): **0 perbedaan**.
- `MainActivity` belum dikompilasi (tidak ada Android SDK di lingkungan kerja); hanya dicek tidak ada error selain simbol Android yang tidak tersedia.
- Belum diuji di perangkat dengan save asli.

## Belum / perlu keputusan
- Di baseline, pemilih warna tema adalah fitur **Pro**. PRO/VIP belum dimigrasi, jadi pemilih saat ini terbuka untuk semua. Hubungkan ke status PRO saat modul itu dipindahkan.
- Logo klub / watermark (`kxCrest`, `clubLogoHTML`) dan `CLUB_BRAND` belum dipindahkan.
- Bahasa Indonesia/English belum ada; teks layar tema masih Indonesia saja.
