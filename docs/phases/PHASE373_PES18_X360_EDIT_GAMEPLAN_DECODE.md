# Phase 373 — PES18 X360 EDIT Team Game Plan decode

Tanggal: 24 Desember 2026  
Branch: \`KeeyX-Update\`  
Source snapshot: \`pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin\`  
Source size: 5,203,344 bytes  
Source SHA-256: \`be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078\`

## Tujuan

Melanjutkan Phase 372 dengan mengurai Game Plan/tactics yang berada setelah Team-Player roster table. Implementasi ini hanya membaca X360 EDIT save. Ini bukan pengganti database DT10 atau sumber Tactics.bin/TacticsFormation.bin.

Referensi struktur eksternal: [PES18 Edit file — Rigged Wiki](https://implyingrigged.info/wiki/Pro_Evolution_Soccer_2018/Edit_file). Referensi tersebut menandai petanya sebagai work in progress; parser KeeyX karena itu tetap melakukan validasi silang terhadap Team dan roster assignment aktual dan tidak mengasumsikan bahwa dokumentasi eksternal saja membuktikan data sumber.

## Implementasi

File baru:
- \`tools/pes_model/pes18_x360_gameplan.py\`
- \`tools/pes_model/tests/test_pes18_x360_gameplan.py\`

Parser memvalidasi kode advanced instruction sesuai batas Edit Mode; nilai Defensive Tight Marking `0x0D` ditolak karena tidak dapat disetel dari EDIT save. Nilai unknown dan padding tetap disimpan mentah.

Parser membaca section:
- Start: \`0x488B74\`
- Record size: \`0x274\` (628 bytes)
- Records: 600 (599 Team + 1 unused slot)
- End exclusive: \`0x4E4B54\`

Setiap Game Plan menghubungkan Team ID dengan 32 roster-slot indexes, tiga preset (Main/Offensive, Defensive, Custom), posisi dan koordinat pemain untuk kick-off/in-possession/out-of-possession, tactical settings, advanced instructions, man-marking indexes, set-piece takers, captain, dan auto settings.

Validasi gagal-tertutup untuk Team ID yang tidak dikenal/duplikat, missing plan, lineup index duplikat/di luar rentang, starter yang menunjuk slot roster kosong, populated roster slots yang hilang dari lineup, taker yang menunjuk slot kosong, enum tactics yang tidak dikenal, slider di luar rentang, dan record reserved yang tidak sesuai. Unknown bytes tetap diekspor sebagai hex; tidak diberi makna yang belum terbukti.

## Hasil pada snapshot terverifikasi

- 599/599 Game Plan Team ID cocok satu-ke-satu dengan Team table.
- 1 record terakhir menggunakan unused marker \`0x03FFFF\`.
- 599 Team memiliki 3 preset masing-masing: 1.797 preset terurai dan lolos validasi enum/range.
- 6.589/6.589 starting-player references (11 per Team) terselesaikan ke player ID yang terisi di Team-Player roster.
- 15.432 lineup indexes non-FF terbaca. Seluruh 15.352 populated roster slots muncul di lineup masing-masing; 80 index tambahan adalah reserve placeholders kosong pada 12 Team dan tidak dipromosikan menjadi pemain.
- 4.253 set-piece/captain/attack-join role references terisi dan seluruhnya terselesaikan ke roster player ID.
- Tidak ada duplicate lineup index dalam Team.
- Seluruh koordinat dan kode posisi diekspor sebagai nilai mentah yang terdokumentasi. Nama formasi tidak ditebak dari koordinat.

Batas akhir section Game Plan terkonfirmasi pada `0x4E4B54`. Sisa file setelahnya adalah **72.252 byte nol** pada snapshot ini. Parser mencatat jumlah tail, status seluruh-nol, dan SHA-256; bila tail pada snapshot lain tidak nol, byte tersebut dilaporkan sebagai unclassified dan tidak ditafsirkan sebagai tabel baru.

## Artefak output

Workflow targeted PES18 menghasilkan:
- \`pes18-x360-gameplan-audit.json\` — summary, source hash, section geometry, counts, validations dan batasan.
- \`pes18-x360-gameplans.csv\` — roster-slot order, resolved player IDs, starters/bench, takers dan auto settings.
- \`pes18-x360-gameplan-presets.csv\` — tiga preset per Team, positions, coordinates, tactics, instructions, serta raw preset bytes.

Workflow \`PES18 Parser Regression\` memasukkan parser dan unit tests baru. Workflow \`PES2018 Targeted Patch Asset Audit\` menjalankan parser pada EDIT snapshot yang diekstrak dari pinned Release dan mengunggah artefaknya. Jalur eksekusi ini tetap manual agar audit aset besar tidak berjalan pada setiap perubahan parser kecil.

## Batas yang masih terbuka

1. Ini adalah snapshot Game Plan dari EDIT save, bukan data game database DT10.
2. Payload eksternal \`Tactics.bin\` dan \`TacticsFormation.bin\` belum ditemukan/diekstrak dari sumber X360 terverifikasi.
3. Player attributes, skills, player appearance customization, transfers dan data pemain yang tidak ada dalam EDIT snapshot masih belum didekode sebagai database lengkap.
4. Delapan puluh reserve placeholders kosong tetap ditandai. Parser tidak mengarang player ID atau mengubah lineup untuk menutup slot tersebut.

Tidak ada perubahan pada UI, navigasi, Music Player atau production assets pada fase ini.
