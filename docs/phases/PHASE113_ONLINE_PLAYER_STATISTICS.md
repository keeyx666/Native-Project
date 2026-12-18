# Phase 113 — Statistik Pemain Liga/Online

- Menambahkan panel native **Statistik Pemain Online** ke dashboard Liga Online.
- Menyediakan akses langsung ke tiga urutan leaderboard: top skor, assist terbanyak, dan rating terbaik.
- Memakai endpoint leaderboard online yang sudah ada (`GET /v1/online/rank?sort=goals|assists|rating`) dan hanya menghitung laga yang laporan kedua pihaknya cocok serta sudah diverifikasi server.
- Menjelaskan cakupan dengan jujur: leaderboard bersifat global dari seluruh laga online terverifikasi, bukan statistik yang difilter per divisi/musim Liga Online.
- Tidak mengubah save Master League atau skema database.

Validasi yang dijalankan: backend syntax check dan test online-league-management. Build Gradle dan pengujian perangkat Android tidak tersedia pada lingkungan ini.
