# Phase 114 — Profil Pemain Online

## Perubahan
- Baris leaderboard pemain kini dapat diketuk untuk membuka profil pemain.
- Profil menampilkan klub, gol, assist, jumlah penampilan, rating rata-rata, gol per laga, dan assist per laga.
- Backend menyediakan endpoint anggota-terautentikasi `GET /v1/online/rank/player?key=...`.
- Endpoint memakai parameter SQL terikat, membatasi panjang key, dan hanya mengembalikan statistik publik pemain; tidak membuka email atau identitas akun.
- Native API client meng-encode key URL dan mengambil profil melalui HTTPS backend yang telah dikonfigurasi.

## Validasi
- `node --check backend/src/server.js`: lulus.
- Tes online match, league management, dan roster: 19/19 lulus.
- Pemeriksaan keseimbangan kurung Java: lulus.
- Build Gradle dan tes perangkat Android belum dilakukan.
