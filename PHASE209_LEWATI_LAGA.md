# Phase 209 — Lewati laga (dihitung KeeyX)

- `MatchEngine.java`: mesin laga deterministik "keeyx-poisson-v1" (SplitMix64, seed = musim/pekan/kandang/tamu).
  Kekuatan = rata-rata CA 11 terbaik; harapan gol 1,35·e^(0,5·selisih/35) (+0,18 kandang), Poisson;
  pencetak gol berbobot posisi × CA², assist 72%. Input sama → hasil sama (dasar tanding lokal/online nanti).
- `MatchDay.java`: tulis satu pekan ke `my_league_state_v1.played[pekan]` dengan format game
  (result, matches semua laga, cpu_player_stats, user_match + keeyx_sim), majukan `fixture`, `completed` di pekan terakhir,
  perbarui ringkasan (poin, M-S-K, peringkat, pekan), gol/assist/main pemainmu. Eropa & liga lain tidak disentuh.
  Save ditandai MATCH_SIMULATED.
- UI: tombol "Lewati laga · dihitung KeeyX" di Beranda & Musim > Jadwal; gerbang VIP (MATCH_SIMULATION),
  konfirmasi, cadangan otomatis, dialog hasil.
- Uji: MatchEngineTest; E2E save asli: 1 musim penuh 20-10-8, peringkat 2, completed=true; ulang = hasil sama.
- PERLU DIUJI di game: buka save setelah lewati laga, cek klasemen & pekan berikutnya.

## 209b — Frame rate
- `KxFps.java`: Pengaturan > FRAME RATE: "Ikut sistem" (default) atau pilih Hz yang didukung layar (60/90/120…).
  Diterapkan ke jendela app (preferredDisplayModeId, Android 6+) saat buka & kembali ke app.
  `KxFps.target()` disiapkan untuk laga langsung nanti (gambar ikut fps ini, logika tetap tick tetap).
