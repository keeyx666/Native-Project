# Phase 81 — Skuad & Formasi Native

## Scope
- Melanjutkan layar skuad native yang sudah ada pada Phase 80.
- Penempatan pemain ke 11 slot starter atau 12 slot cadangan dengan model swap saat slot tujuan terisi.
- Memindahkan pemain ke cadangan, menetapkan kapten, dan mengedit koordinat formasi ofensif/defensif.
- Semua perubahan menandai `SaveDocument` sebagai dirty; ekspor `.Xsave` tetap menjadi langkah persistensi ke file.

## Safety and data integrity
- Identitas pemain memakai pasangan `gameplayer_id.id` dan `gameplayer_id.serial`.
- Slot match squad dibatasi 0–22; reserve memakai sentinel 255.
- Koordinat formasi dibatasi 0–100.
- Tidak mengubah daftar pemain atau menghapus pemain pada tahap ini.

## Automated coverage added
- Slot swap dan tidak ada duplikasi slot pada operasi swap.
- Pindah ke cadangan dan perubahan kapten.
- Edit koordinat ofensif serta validasi batas koordinat.
- Penolakan pemain yang tidak dikenal dan slot di luar rentang.

## Verification status
Source-level tests were added. Android/Gradle execution was not available in this environment; run the repository's GitHub Actions workflow before treating the APK as build-verified. Changes remain in the active in-memory save until the user exports `.Xsave`.
