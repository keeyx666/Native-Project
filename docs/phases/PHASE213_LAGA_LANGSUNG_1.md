# Phase 213 — Laga langsung tahap 1 (tonton)

- `LiveMatchSim.java`: simulasi visual 4-3-3, 1 tick = 1 detik laga (5400 tick). Umpan, rebut bola, tembakan
  diselamatkan/melebar; gol diperankan tepat pada menit & pencetak dari MatchEngine (skor PASTI sama; diuji 300 seed).
  Acak dari seed laga → dua HP melihat gerakan identik (tanding lokal).
- `LiveMatchView.java`: layar penuh, lapangan di-cache (bitmap), tanpa alokasi per frame; logika 15 tick/detik × 1/2/4/8×,
  gambar ikut refresh layar (postInvalidateOnAnimation) + interpolasi. Mode ringan: tanpa garis-garis rumput & nama.
- Kontrol: Jeda / kecepatan / Hasil / Tutup; gamepad A/Start = jeda, L1/R1 (atau D-pad) = kecepatan, Y = hasil, B = keluar.
- Dipakai di: Lewati laga → "Main & tonton"; Tanding lokal (tonton dulu, lalu hasil).
- Tahap 2 nanti: kendalikan pemain (stik/sentuh), opsi driver Turnip untuk renderer Vulkan.

## 213b — Selebrasi gol
- Tiap gol: laga berhenti ±3,6 detik (2 detik bila 4×/8×). Ketuk layar / tombol A = lewati.
- Kartu pencetak gol (avatar orisinal: inisial + warna tim, bukan foto game): GOL!, nama, menit, assist,
  label BRACE / HAT-TRICK untuk gol ke-2/ke-3 di laga itu.
- Pencetak lari ke pojok, rekan setim mengerubungi, konfeti warna tim (mode ringan: 24 keping).
