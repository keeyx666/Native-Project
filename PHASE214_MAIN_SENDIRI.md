# Phase 214 — Laga langsung tahap 2: Main sendiri

- Lewati laga → pilihan: "Lewati · hasil langsung" / "Tonton laga" / "Main sendiri (kendalikan pemain)".
- `PlayMatch.java`: fisika 2D (meter, 105×68), 60 tick/detik, 90 menit = 5 menit nyata, jeda babak.
  Oper (pilih teman searah stik + umpan terobosan ke arah lari), tembak (akurasi dari CA & jarak), tekel/sliding,
  kiper (peluang penyelamatan dari CA kiper & kecepatan bola), lemparan ke dalam, tendangan gawang, sepak pojok.
  AI: posisi formasi ikut bola, pengejar terdekat, umpan memilih jalur aman, menembak di kotak.
  Diam >1,5 detik → pemainmu dikendalikan AI. Uji AI-vs-AI: ±3,2 gol/laga; CA 180 vs 150 → 59:39 gol.
- `PlayMatchView.java`: kamera ikut bola (lanskap ±90×36 m), stik mengambang + TEMBAK/OPER/LARI
  (saat bertahan: TEKEL/GANTI). Gamepad: stik/D-pad, A oper/ganti, B/X tembak/tekel, LB ganti, RB lari,
  Start jeda, Back/Select keluar. `GoalFx.java`: kartu gol & konfeti dipakai bersama mode tonton.
- Hasil: laga klubmu = skor & pencetak gol dari permainan (model "keeyx-live-v1"), laga lain dihitung MatchEngine.
  Keluar di tengah laga → hasil dihitung KeeyX. Cadangan otomatis sebelum menulis.
- Tahap 3: tanding lokal dengan kontrol langsung (sinkron input antar-HP).
