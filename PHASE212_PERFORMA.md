# Phase 212 — Patch performa

Diukur di save asli (JVM; di HP kentang kira-kira 5–10× lebih lambat):
- Buka save (PBKDF2 210k + gunzip + JSON) 628 ms di thread UI → sekarang di thread latar + dialog "Membuka save…".
  Ekspor juga di thread latar ("Mengenkripsi & menyimpan…"). Mencegah layar beku / "App tidak merespons".
- Parse pemain tiap render tab ~25 ms → `NativeCareerRepository.playerView(i)` (cache tampilan, otomatis
  diperbarui saat writePlayer) → ~0,1 ms. Jalur edit tetap `player(i)` (salinan baru).
- Sudah ada & dipertahankan: kompres gzip di format .Xsave, mode ringan (KxPerf), logo setengah ukuran di HP kentang.
- Ekspor kini hanya menolak schema lebih baru (SaveGuard.exportProblem); cek struktur penuh tetap di jalur edit.

## Driver GPU Turnip/Adreno (GitHub)
Tidak dipasang sekarang: KeeyX menggambar dengan View Android (driver sistem), bukan Vulkan native, jadi driver custom
tidak berpengaruh. Rencana untuk Laga langsung: renderer Vulkan + libadrenotools (BSD-2) memuat driver Turnip (Mesa, MIT)
pilihan pemain — opsional, khusus Snapdragon/Adreno, default tetap driver sistem.
