# Phase 226 — Skala huruf & radius seragam
- `KxUi.snapSp()`: ukuran teks pecahan (9.5/10.5/11.5/12.5/13.5/14.5 sp) dibulatkan ke sp utuh di `text()`, `caps()`, `single()`, `led()`, `num()`, sehingga jenjang huruf konsisten (12, 13, 14, 15, ...).
- `ledBoard()` kini memakai `snapRadius()` seperti `rect()`/`ripple()`.
- Tidak ada perubahan logika. Belum dibangun/diuji di perangkat (tidak ada Android SDK); cek visual di HP.

## Skala jarak (semua layar)
- `KxUi.snapGap()`: jarak ganjil >2 dp (3, 5, 7, 9, 11, 13) naik ke genap terdekat. Dipakai di `margins()`, `weight()`, `weightFill()`.
- 38 nilai `setPadding(...)` ganjil di GameScreens, CareerScreens, KxUi, GameShell diseragamkan (±1 dp). Ukuran elemen (ikon, titik, tinggi) tidak diubah.
- Diperiksa: javac tidak menemukan galat sintaks pada 4 file itu. Build Gradle dan cek visual di HP tetap diperlukan.

## Kode & dokumen
- 19 impor Java tak terpakai/duplikat dihapus di 12 file (tanpa perubahan logika).
- `docs/phases/INDEX.md`: indeks semua catatan fase.
- Tambah .gitignore (build, IDE, keystore/.pem/.env) dan bagian 'Struktur folder' di README.
- GameScreens: 11 fungsi statis murni (msg, join, styleLabel, gradeColor, group, roleLabel, intensity, dayLabel, financeLabel, styleNote, coachAttrLabel) dipindah ke GameLabels.java (4238 -> 4128 baris). Diverifikasi: himpunan simbol tak-terselesaikan javac identik sebelum/sesudah.

## Teks tidak patah/menumpuk
- `KxUi.oneLine()`: `num()`, `posChip()`, `chip()`, `outlineChip()` (dan lencana rating/formBox lewat `num()`) dipaksa satu baris dengan elipsis, supaya angka, chip, dan lencana tidak patah jadi dua baris di layar sempit.
- Padding chip posisi diseragamkan dengan chip lain (10/4 dp).
