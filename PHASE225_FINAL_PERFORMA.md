# Phase 225 — Final 1.0.0 (build 10003)
- UI: header tanpa subjudul dobel saat belum ada save; tombol musik di atas nav bawah + bilah sistem (inset);
  Data Pack tanpa "Cara pasang", status tersembunyi saat kosong, cegah unduhan dobel; ±25 teks penjelasan dihapus/diringkas;
  catatan teknis (SDK/backend) tidak tampil; tab Akun & Wallet disembunyikan; Tentang: "KeeyX 1.0.0 · © KeeyX.Corp" (nomor build tidak ditampilkan).
- Main sendiri: Tactics (formasi lewat PlayMatch.playSlots, gaya → perilaku AI, bonus coaching), Stamina (kecepatan/duel/umpan/tembakan
  turun saat lelah), pergantian sesuai rencana atau otomatis (65/75/85'), bar stamina pemain yang dikendalikan, label taktik di papan skor.
  Keseimbangan diuji: tim kuat menang di dua sisi (54:34, 60:24), 30 kombinasi formasi×gaya tanpa error.
- Performa penuh bawaan semua HP (KxPerf mode "full", KxFps MAX = refresh tertinggi), keep screen on saat laga, appCategory=game.
- Tes: 189/189 lolos.
- Beta test: BuildConfig.KEEYX_BETA (bawaan true; final: -PkeeyxBeta=false / env KEEYX_BETA=false). KxVersion.label() = "1.0.0 Beta";
  pil BETA di samping logo header, intro, layar "Yang baru", Tentang. Nomor build tidak ditampilkan.
