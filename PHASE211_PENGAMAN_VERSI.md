# Phase 211 — Pengaman versi save

- `SaveGuard.java`: cek schema (maks dikenal = 6), kolom tabel gameplayers (id/serial/json) & squads (json),
  meta, dan my_league_state_v1. Gagal → MODE LIHAT SAJA.
- Diblokir di 2 lapis: repo (commitMeta, writePlayer, setBudget) dan SaveFileCodec.write (ekspor) → semua jalur edit
  aman, termasuk layar lama.
- Beranda menampilkan panel "MODE LIHAT SAJA" + alasan; tombol Lewati laga disembunyikan.
- Update game nanti: periksa format baru, lalu naikkan SaveGuard.KNOWN_SCHEMA_MAX.
- Uji: SaveGuardTest (3), save asli tetap bisa diedit.
