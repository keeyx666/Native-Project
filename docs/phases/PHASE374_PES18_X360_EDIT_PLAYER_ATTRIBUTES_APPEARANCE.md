# Phase 374 — PES18 X360 EDIT player attributes and appearance decode

Tanggal: 24 Desember 2026  
Branch: \`KeeyX-Update\`  
Source snapshot: \`pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin\`  
Source size: 5,203,344 bytes  
Source SHA-256: \`be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078\`

## Hasil

Parser baru memisahkan setiap record X360 menjadi:
- player data: 0x74 (116) byte;
- player appearance entry: 0x48 (72) byte;
- total stride: 0xBC (188) byte.

Ini menjelaskan mengapa parser roster Phase 372 memakai stride 0xBC: satu baris bukan hanya atribut pemain, tetapi juga blok appearance tepat setelahnya.

Parser membaca identitas, nama/print name, nationality-region ID, tinggi/berat, umur, 23 field ability, registered position, playing style, weak-foot strength/accuracy/usage, form, injury resistance, 13 playable-position ratings, 28 player-skill flags, dan 7 COM-play-style flags.

Blok appearance mengekspor key pemain, flag edit face/hairstyle/physique/strip, boot/glove IDs, kit settings, 14 parameter physique, parameter face, skin/face types, warna rambut/alis/facial hair, hairstyle controls, serta byte mentah yang belum punya semantik.

The player motion section also exports seven documented packed fields as encoded and one-based in-game values: free kick, arm movement (dribbling/running), corner kick, hunching (dribbling/running), and penalty kick. The adjacent undocumented motion bits remain raw.

Semua bitfield dibaca MSB-first mengikuti offset/ukuran yang didokumentasikan. Parser mempertahankan raw field dan tidak menebak arti padding/unknown bytes.

## Validasi pada snapshot

- Player records: **19,315**.
- Player IDs big-endian: unik dan strictly increasing.
- Player name nonempty: **19,312/19,315**.
- Ability rating values: seluruh field yang didekode berada pada rentang dokumentasi 40–99.
- Age: seluruh record berada pada rentang 15–50.
- Playable-position ratings: seluruh value berada pada rentang 0–2.
- Appearance entry key nonzero: **19,191**; seluruh 19,191 key cocok tepat dengan raw Player ID record yang sama.
- Appearance entry key zero: **124**; tetap ditandai tanpa menyimpulkan bahwa pemain tidak punya model.
- Player-skill count: tidak ada record melebihi 10.
- COM style count: satu record memiliki 6 bit aktif, melebihi batas 5 yang dicatat referensi. Parser hanya memberi warning; data tidak dibuang atau dikoreksi.
- Empty player names: tiga record diberi warning dan dipertahankan.

Field pada offset 0x74 adalah key Player ID untuk appearance entry yang menyusul, bukan pointer ke appearance asset eksternal. Ini memperjelas istilah “appearance reference” yang digunakan pada catatan awal Phase 369/372.

## Implementasi dan tes

File baru:
- \`tools/pes_model/pes18_x360_player_data.py\`
- \`tools/pes_model/tests/test_pes18_x360_player_data.py\`

Tes mencakup MSB-first bit reader, atribut/player-name parsing, posisi dan style, appearance-key matching, zero appearance key, COM-style anomaly preservation, duplicate/order ID rejection, invalid UTF-8, dan truncated table bounds.

Workflow:
- \`PES18 Parser Regression\` menjalankan unit tests parser baru.
- \`PES2018 Targeted Patch Asset Audit\` menjalankan parser terhadap EDIT snapshot asli dan mengunggah CSV/JSON audit sebagai artefak.

CSV output:
- \`pes18-x360-player-details.csv\`
- \`pes18-x360-player-appearance.csv\`
- \`pes18-x360-player-data-audit.json\`

## Batas interpretasi

Dokumentasi struktur EDIT publik yang dipakai adalah referensi komunitas yang secara eksplisit ditandai work in progress. Hasil ini membuktikan geometri, byte bounds, rentang data, dan konsistensi internal snapshot; belum merupakan round-trip export/import dari game atau cross-check independen terhadap DT10 Player.bin.

Ini tetap merupakan data yang tersimpan di EDIT save. Database penuh DT10 X360, termasuk pemain yang tidak ada di EDIT save dan payload asli Player.bin/PlayerAssignment.bin/Team.bin/Tactics.bin/TacticsFormation.bin, masih memerlukan sumber game X360 yang sah dan terverifikasi.

Tidak ada perubahan pada UI, navigasi, Music Player atau production assets.
