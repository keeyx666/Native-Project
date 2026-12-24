# Phase 371 — PES18 identity evidence and audit-cost correction

Tanggal: 24 Desember 2026
Branch: KeeyX-Update
Starting checkpoint: 274aca5081d406d7a21b05580ec9cbf465054d2d

## Perubahan kerja pada fase ini

Parser CRI UTF sudah diperbaiki untuk membaca tipe 0–11 sesuai signedness dan lebar datanya, termasuk signed integer dan float64. Referensi string/data mendapat validasi batas. Ringkasan batch CPK juga mempertahankan packet dan TOC diagnostics saat laporan dipadatkan.

Commit kode:
- 21975fdd316eb420ee58306ec6b67cd6ee700b6f — CRI UTF numeric decoding.
- 765291ca4a538b90088db4161fa7f4ad6f2a5a94 — numeric regression tests.
- 115969712b66c1596767a5277930db1798ab065d — retain nested CPK diagnostics.
- bed97551de98c1fd7fcd63f6e318a34da38564dd — diagnostic regression test.
- b57f6e0c1f1a0029528adb04824d10bd2a44f6c6 — fixture correction.

PES18 Parser Regression #23 (51572833237) selesai SUCCESS: parser compile berhasil dan 56 tests passed. Native run #2529 dibatalkan sebelum job berjalan; perubahan fase ini hanya menyentuh tooling Python dan workflow audit, bukan kode Android.

## Bukti identitas pemain yang ternyata sudah tersedia

Artefak targeted audit run 51562026906 (pes2018-targeted-patch-assets-audit) sudah berisi hasil ekstraksi dan validasi struktur save EDIT. Tidak perlu mengunduh ulang aset besar untuk memakai bukti ini.

Sumber EDIT:
- Member: pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin.
- Ukuran: 5,203,344 byte.
- SHA-256: be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078.
- Varian header yang diparse: player count 19,315, team count 599.
- Player records: 19,315 × 188 byte; 19,312 nama pemain tidak kosong.
- Ini adalah identity index, bukan database atribut lengkap. Team count berasal dari header; tabel tim/assignment belum dinyatakan tervalidasi.

Parser identity melaporkan ID BE unik dan meningkat ketat; kandidat LE unik tetapi tidak meningkat ketat. 19,191 record punya appearance reference non-zero, dan raw bytes player ID sama dengan raw bytes appearance reference pada 19,191 record.

## Cross-check byte order — bukti kuat, belum dipromosikan

Sumber pembanding:
- dt36_x36.cpk terverifikasi dengan ukuran 1,720,875,070 byte dan SHA-256 182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347.
- PlayerAppearance.bin: 797,400 byte, 13,290 record pada index yang dihasilkan.

Hasil existing cross-check:
- Big-endian candidate: overlap 12,026 / 13,290; appearance-index coverage 90.4891%; roster coverage 62.2625%.
- Little-endian candidate: overlap 0; coverage 0%.
- Validator lama tetap menghasilkan inconclusive karena gate meminta appearance coverage 95% dan roster coverage 90%.

Interpretasi yang aman: data mendukung kandidat big-endian jauh lebih kuat daripada little-endian, tetapi validator tidak memilihnya. Jangan menganggap semua 19,315 ID final atau mengisi ID yang tidak cocok. Investigasi berikutnya perlu menjelaskan 1,264 appearance ID yang tidak overlap dan 7,289 roster candidate yang tidak ada dalam appearance index, serta semantik 936 ID ber-bit tinggi sebelum mengubah gate validator.

## Hal yang belum selesai

1. Atribut, posisi, skill, weak foot, team assignment dan transfer tidak didekode/tervalidasi dari EDIT save.
2. Sumber DT10 Xbox 360 (dt10_x36.cpk) atau database roster/atribut setara belum ditemukan.
3. Player.bin, PlayerAssignment.bin dan Team.bin belum diperoleh dari CPK Xbox 360 yang terverifikasi.
4. Audit generik aset ZIP menemukan 170 CPK members, tetapi tidak menemukan exact database paths pada direktori yang berhasil divalidasi. TOC parsial/gagal tetap unknown, bukan bukti ketiadaan.
5. dt40_all.cpk dan dt41_eng_all.cpk sudah berhasil diparse penuh oleh targeted audit lama: 39 dan 10 TOC entries. Keduanya adalah paket audio/callname, bukan roster.
6. Callname patch data.bin ditolak oleh parser payload EDIT umum (implausible player count: 29515), sementara identity-only parser X360 mengenali header variant dengan count 19,315. Perbedaan parser ini harus tetap dicatat; hasil identity index tidak boleh disebut validasi penuh save payload.

## Audit berat tidak lagi berjalan otomatis pada setiap edit parser

PES2018 Extra Release Asset Audit mengunduh tujuh volume RAR, total kira-kira 11.76 GB, lalu reassemble dan memeriksa 36 paket. Sebelumnya perubahan pada parser/test langsung memicu ulang proses besar ini, padahal parser regression terpisah sudah tersedia.

Workflow .github/workflows/pes2018-extra-release-assets-audit.yml sekarang manual dispatch saja. Audit penuh dapat dijalankan sengaja saat memang ada perubahan sumber/aset yang memerlukan pemindaian ulang. Perubahan parser biasa menggunakan PES18 Parser Regression yang ringan.

Run #70 (51572833246) yang sudah terlanjur dimulai sebelum trigger diubah kini sudah menyelesaikan reassembly dan langkah sequential audit seluruh 36 embedded CPK (step 9: SUCCESS). Saat catatan ini diperbarui, workflow masih menjalankan probe aset nested lanjutan (step 10); laporan akhir dan artifact run tersebut belum tersedia. Perubahan trigger ini tidak membatalkan run aktif. Tidak perlu menunggu run itu untuk memakai bukti identity index dan artefak targeted yang sudah berhasil dihasilkan.

## Data Pack dan aplikasi

PESDB Release Data Pack v0.3.0 sudah published secara terpisah dengan 30 mapping terverifikasi. Ini tidak sama dengan roster PES2018 Xbox 360 dan tidak digunakan untuk mengarang crosswalk.

Tidak ada aset CPK atau mapping baru yang disalin ke production assets. UI, navigasi, Music Player, dan branding tetap dipertahankan:
- Three Worlds, One Universe
- Your Football, Your Control.

## Lanjutan langsung

1. Validasi format tabel Team dan team assignment pada EDIT save memakai sumber acuan independen.
2. Audit parser semantik ID PlayerAppearance.bin; bedakan ID player dari record/flag khusus sebelum melonggarkan threshold byte-order.
3. Cari sumber DT10 X360 yang sah; parsing hanya setelah ukuran/hash/header dan TOC schema terbukti.
4. Decode atribut hanya setelah bit layout tervalidasi terhadap ekspor acuan, bukan berdasarkan asumsi urutan byte.

Status fase: parser regression hijau; identity index PES18 X360 tersedia; endianness BE kuat sebagai kandidat tetapi belum dipromosikan; database atribut lengkap/DT10 masih blocker.
