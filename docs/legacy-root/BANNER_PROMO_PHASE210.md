# Phase 210 — Banner promo dalam game

Atur banner kapan saja: edit promo.json di root repo (GitHub, bisa dari HP).
Kolom: enabled (true/false), id (ganti id untuk memunculkan lagi bagi yang sudah menutup),
title, text, url (opsional, harus https), color (hex), start/end (UTC, kosongkan = tanpa batas), dismissible.

Pasang di layar utama (setelah layout dibuat):
  PromoBanner.attach(this, rootLayout);   // rootLayout = LinearLayout vertikal
Butuh izin INTERNET. Repo harus publik agar raw.githubusercontent.com bisa dibaca;
jika privat, pindahkan promo.json ke tempat publik dan ubah PromoConfig.URL.
