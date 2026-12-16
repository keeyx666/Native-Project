# Phase 227 — Disamakan dengan index.html (komponen)
Acuan: CSS di source-reference/index.html.
- Warna status mengikut variabel index: --ok #3ecf8e (GREEN), --warn #ffb454 (YELLOW), --bad #ff6b6b (RED), --ac #5aa2ff (BLUE). Sebelumnya 34D399/F5C542/F2545B/5B9DFF; kode lain (PitchView, GameData, PlayMatchView) sudah memakai nilai index.
- Chip (posisi, status, outline): pil penuh (border-radius 99px) seperti .chip/.tag.
- Kotak statistik (.stat): sudut 12, padding 10/12, angka 20 (index 17px; dinaikkan agar terbaca di HP).
- Judul seksi (.card h2): 14, huruf besar, letter-spacing .02em.
- Kolom isian: `KxUi.styleInput()` (latar --inp #0f172a, garis --line, sudut 10, fokus garis aksen 2dp, tinggi 48dp). 10 EditText di GameScreens (taktik/titik formasi, cari lagu, cari pasar, kode VIP, link & password Data Pack, slug lambang, angka kontrak) + dialog angka di CareerScreens sebelumnya memakai tampilan bawaan Android. CareerScreens.styleInput kini mendelegasikan ke KxUi.
- Label isian 0xFF888888 → warna MUTED.
- Belum diubah: dialog lama di MainActivity (top-up, kata sandi akun, pencarian). Belum dibangun/diuji di perangkat.
