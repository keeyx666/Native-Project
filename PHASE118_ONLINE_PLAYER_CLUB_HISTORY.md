# Phase 118 — Statistik Pemain per Klub & Riwayat Klub per Musim

## Implementasi
- Profil pemain online kini menyertakan `club_history`: klub yang tercatat pada setiap musim/divisi kompetitif, beserta gol, assist, penampilan, dan rating.
- Dialog profil pemain native menampilkan ringkasan riwayat klub per musim.
- Endpoint terautentikasi `GET /v1/online/rank/club?name=<club>` menyediakan agregat performa klub (gol, assist, total penampilan pemain, jumlah pemain, rating rata-rata) dan maksimal 20 pemain teratas. Mendukung filter `division` dan `season_id`.
- Native API client menyediakan `clubProfile(...)` untuk mengambil statistik klub.

## Batasan data
Riwayat klub per musim bukan log transfer resmi. KeeyX Online belum memiliki sistem transfer antarklub online yang tercatat sebagai event; karena itu fase ini tidak mengarang tanggal transfer atau menyebut perpindahan sebagai transfer terverifikasi. Riwayat transfer resmi baru dapat ditampilkan setelah alur transfer online dibuat dan setiap perpindahan dicatat server.

## Validasi
- `node --check backend/src/server.js`: lulus.
- Tes backend online-match, online-league-management, online-league-roster: 19/19 lulus.
- Migrasi database tambahan tidak diperlukan; menggunakan tabel statistik musim yang sudah ada.
- Build Gradle, tes perangkat Android, dan uji API terhadap database aktif belum dilakukan.
