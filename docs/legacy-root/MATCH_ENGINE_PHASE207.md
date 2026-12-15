# Phase 207 — Mesin laga (KXM1)

File baru:
- app/src/main/java/com/keey/x/MatchEngine.java — simulasi 90 menit deterministik (Java murni, bilangan bulat).
- app/src/test/java/com/keey/x/MatchEngineTest.java — tes JVM (determinisme, konsistensi skor/event, realisme gol, keunggulan tim kuat/kandang, verifikasi sidik jari, vektor emas).
- backend/src/match-engine.mjs — port JS untuk verifikasi server (mode online).
- backend/test/match-engine.test.js — tes paritas dengan vektor emas yang sama.

Kontrak: urutan pemanggilan RNG dan rumus tidak boleh diubah di satu sisi saja. Bila perlu diubah, naikkan VERSION (KXM1 -> KXM2) di Java dan JS, lalu perbarui vektor emas.
Terverifikasi: 400 laga acak (termasuk susunan tanpa GK/FW) menghasilkan sidik jari identik di Java dan JS.
Belum dikerjakan: menghubungkan mesin ke layar (tombol "Mainkan laga"), menulis hasil ke save, dan endpoint server.
