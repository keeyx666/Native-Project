# Phase 223 — Kerangka UI disamakan dengan index.html

Acuan: source-reference/index.html (dibuka di Chrome dengan save asli, diukur gaya komputasinya).
Token warna/kartu/tombol/isian sudah sama sejak Phase 219 (KxUi). Phase ini menyamakan KERANGKA:

- Header potret (GameShell.headerBand): bilah datar BG 92%, logo teks "Keey"+"X" (X warna aksen), baris kecil
  nama klub · musim/liga, tombol [putar] [Buka] [Simpan] bersudut 10 dp (Buka = garis #18233b/#2a3a5c,
  Simpan = biru #2f6fd6), titik kuning di Simpan bila ada perubahan belum diekspor, garis 1 dp di bawah.
- Navigasi bawah potret: bilah penuh menempel di dasar (tinggi 70 dp, bukan pil melayang), sudut atas 22 dp,
  gradasi bawah→atas (aksen 22% di atas BG2 ≈ #193465 → #121a2e), elevasi; tab aktif: penanda 26×4 dp di atas ikon,
  ikon + label warna aksen. Navigasi sistem Android ikut warna dasar bilah.
- Lanskap: bilah atas memakai logo KeeyX + tombol yang sama, garis bawah; dock kiri berlatar BG2, item aktif tint aksen.
- Status bar = BG (datar seperti header asli).
- Belum dibangun/diuji di perangkat.
