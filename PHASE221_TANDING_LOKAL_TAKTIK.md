# Phase 221 — Tanding lokal: taktik & pergantian ikut sinkron

- `LocalMatch` protokol v2 (`keeyx-local-2`): paket hello membawa `t` = {f formasi, s gaya, c manajer, fit kebugaran, subs[{m, out, in{k,g,ca,n}}]}.
- Kedua HP menghitung `MatchEngine.play(home, away, seed, homeT, awayT)` dengan taktik KEDUA sisi → hasil tetap identik. Hash verifikasi kini mencakup skor, pencetak, dan taktik.
- Data lawan disaring (`tacticsOf`): kebugaran dibatasi 0,95–1,05, maksimal 5 pergantian, pemain keluar harus ada di susunan utama, tidak boleh dobel, formasi/gaya tidak dikenal diganti bawaan.
- `GameScreens`: tim lokal memakai `TacticsStore.current`; `watchLocal` menampilkan formasi & manajer milikmu lewat `LiveMatchView.show(..., mine, mineIsHome, ...)`.
- Versi lama (v1) ditolak dengan pesan "Samakan versi KeeyX".
- Diuji (harness javac di luar Gradle + stub org.json): kedua sisi verified, skor sama, pergantian tak valid dibuang, taktik menyerang menaikkan xG. Tes JUnit baru di `LocalMatchTest` (belum dijalankan di Gradle).
- Belum: ubah taktik/pergantian di tengah laga secara langsung (butuh simulasi per menit yang saling kirim input), mode Main sendiri 2 HP, tampilan 3D/2.5D.

## Perbaikan setelah uji di HP (221b)
- `KxSplash`: `finish()` tidak lagi dipanggil dari dalam `onDraw` (view dilepas lewat `post`), dugaan penyebab app tertutup di akhir intro.
- `MainActivity`: laporan crash sesi sebelumnya ditampilkan sebelum intro, bukan sesudahnya.
- `StaminaTest.earlySubBeatsLateSub` diperbaiki (satu pergantian tidak bisa mengalahkan rencana otomatis 3 pergantian).
- Catatan build: workflow mengekstrak `KeeyX.zip` di akar repo dan menimpa isi repo; unggah zip itu, bukan file lepas.

## 221c — Bahasa campur (Indonesia/Inggris)
- Penyebab: Android melaporkan bahasa Indonesia sebagai "in", bukan "id". `Lang.refresh` menganggapnya bahasa asing, jadi layar utama diterjemahkan ke Inggris di HP berbahasa Indonesia, sedangkan layar editor (CareerScreens, tidak memakai `Lang.t`) tetap Indonesia.
- Perbaikan: `Lang.normalize` ("in" → "id"), dipakai juga di `KeeyXLocale`. Tes baru di `LangTest`.
- Belum: layar editor (CareerScreens) belum diterjemahkan untuk bahasa non-Indonesia.
