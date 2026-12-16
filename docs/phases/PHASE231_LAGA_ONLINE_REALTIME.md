# Phase 231 — Laga online realtime (tahap 1: taktik & pergantian live)

- Tombol **Laga online REALTIME** di beranda. Antrean terpisah dari laga simulasi (kolom `live`).
- **Jam laga dari server**: kickoff 10 dtk setelah lawan ditemukan, 1 menit laga = 1,5 dtk (`LIVE_SECONDS_PER_MINUTE`, 0,5–5). Laga 90 menit ≈ 2 menit 15 detik.
- **Mesin per menit** `LiveEngine` (murni Java): peluang gol tiap menit dari harapan gol × taktik berlaku × kekuatan 11 pemain di lapangan (dikurangi kelelahan). Fungsi murni dari seed + log aksi, jadi kedua HP menghitung skor yang sama persis.
- **Aksi live**: ganti formasi, gaya main, dan pemain (maks 5, hanya dari bangku, tidak boleh dobel). Server memvalidasi, memberi menit berlaku = menit sekarang + 4, menyimpan di `online_live_events`, lalu kedua HP mengambilnya tiap 1 dtk. Aksi tidak pernah mengubah menit yang sudah lewat.
- Selesai menit 90: kedua HP melapor daftar gol; rank hanya bertambah bila laporan identik (sama seperti laga simulasi). Laporan sebelum menit 90 ditolak server.
- Paket tim kini membawa `bangku` (maks 12 pemain). Tanding lokal tidak terpengaruh.
- Backend: migrasi `019_online_live.sql`, endpoint `GET /v1/online/live/:id?since=N`, `POST /v1/online/live/:id/action`.
- Tes: `LiveEngine` diuji dengan JDK (deterministik, aksi hanya memengaruhi menit berikutnya, menyerang > bertahan, pergantian sah/tidak sah); `backend/test/online-match.test.js` lulus; `LiveEngineTest` (JUnit) belum dijalankan lewat Gradle.
- Belum: kode Android (`LiveOnlineMatch`, tombol, klien API) belum dikompilasi; tampilan masih teks (skor, jam, daftar gol), belum animasi lapangan; kontrol manual dua pemain (operan/tembakan) = tahap 2.
- Jalankan `npm run migrate` di server sebelum dipakai.

## Rapikan UI (231b)
- Beranda: empat tombol bertumpuk diganti satu kartu **MAIN BERSAMA** (Laga realtime sebagai tombol utama, Simulasi + Rank sebaris, lalu Tanding lokal), tiap mode dengan keterangan satu baris.
- Layar realtime: papan skor (nama klub berwarna tim, skor besar, chip menit), kartu GOL, kartu TAKTIK KAMU. Formasi dan gaya main berupa grid 3 kolom (sebelumnya 6 tombol dalam satu baris yang kepotong di HP); kelima gaya main kini tersedia. Baris "Sekarang → berikutnya" memperlihatkan taktik yang sedang berlaku dan yang sudah dijadwalkan. Setelah laga: panel taktik disembunyikan, hasil (Menang/Seri/Kalah) di chip, status pencatatan rank di bawah papan skor, tombol jadi "Tutup".
- Tabel rank: garis pemisah antar baris, medali emas/perak/perunggu untuk 3 teratas, kolom yang sedang diurutkan berwarna aksen, petunjuk cara mengurutkan.
- Belum dikompilasi/diuji di perangkat (tidak ada Gradle di lingkungan kerja).
