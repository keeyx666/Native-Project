# Phase 230 — Laga online (simulasi) + Rank pemain

- Tombol baru di beranda: **Laga online** dan **Rank online**. Butuh login akun dan backend aktif.
- Alur laga: kirim tim ke antrean server → server memasangkan dua pemain dan memberi `nonce` untuk masing-masing → kedua HP menghitung `MatchEngine.play` (sama persis seperti Tanding lokal) → kedua HP melapor daftar gol.
- Server hanya mencatat statistik bila laporan kedua pihak **identik** dan semua pencetak/pengumpan ada di skuad tim itu. Laporan berbeda → laga dibatalkan (`void`), tidak masuk rank.
- Rank = **satu tabel** berisi 50 pemain. Ketuk judul kolom **Gol / Ast / Rating** untuk mengganti urutan (top skor, top assist, pemain terbaik).
- Rating pemain per laga dihitung server: 6,0 + 1,0 per gol + 0,6 per assist, ±0,3/0,2 untuk menang/kalah, dibatasi 3,0–10,0; rank memakai rata-rata per laga.
- Backend: migrasi `018_online_match_rank.sql`, modul `online-match.mjs`, endpoint `POST/GET/DELETE /v1/online/queue`, `POST /v1/online/matches/:id/result`, `GET /v1/online/rank?sort=goals|assists|rating`. Tes: `backend/test/online-match.test.js` (lulus).
- Belum: kode Android belum dikompilasi (tidak ada Gradle di lingkungan ini); susunan pemain masih dikirim dari HP sehingga data klub/pemain bisa dipalsukan oleh klien yang dimodifikasi; belum ada musim/reset rank.
- Jalankan `npm run migrate` di server sebelum memakai fitur ini.
