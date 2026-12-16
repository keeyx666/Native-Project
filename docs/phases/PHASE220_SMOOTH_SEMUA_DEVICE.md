# Phase 220 — Lancar di semua perangkat
Fokus diubah dari renderer Vulkan/Turnip ke kelancaran umum (KeeyX menggambar dengan View Android, jadi driver custom tidak berpengaruh; Vulkan/Turnip ditunda, tetap opsional di masa depan).

- **Tiga tingkat kualitas** (`KxPerf.tier`): Tinggi / Sedang / Hemat. Bawaan perangkat: Hemat = mode ringan lama (RAM rendah, ≤4 inti, dst.); Sedang = Android < 9, RAM < ±5 GB, atau ≤ 6 inti; sisanya Tinggi. Mode manual Nyala = Hemat, Mati = Tinggi (tanpa penyesuaian otomatis).
- **Batas frame animasi** (`KxPerf.nextFrame`): Tinggi ikut refresh layar; Sedang laga ±40 fps, animasi lain 30 fps; Hemat 30 fps. Gerak laga memakai interpolasi waktu nyata, jadi tetap halus dan hasil laga tidak berubah.
- **Penyesuaian otomatis** (`KxJank` + `FrameGovernor`, murni dan dites): selama layar beranimasi (laga langsung, main sendiri, kaset musik) terpasang, selang frame dipantau lewat Choreographer. Bila >30% dari 120 frame lebih lambat dari ±36 fps, tingkat turun satu langkah, disimpan (`kx_learned_tier`) dan muncul toast. Hanya mode Otomatis. Tombol "Atur ulang penyesuaian otomatis" di Pengaturan > Tampilan. Ambang tetap 60 fps agar layar 90/120 Hz yang stabil di 60 fps tidak salah dianggap tersendat. Intro (KxSplash) sengaja tidak dipantau (JIT dingin).
- **Playlist besar**: `MusicNow.poll` tidak lagi mengurai JSON antrean tiap 350 ms bila antrean/indeks tidak berubah.
- Belum dites di HP; ambang (28 ms, 30%, RAM 5 GB) mungkin perlu disetel setelah uji di beberapa HP.
