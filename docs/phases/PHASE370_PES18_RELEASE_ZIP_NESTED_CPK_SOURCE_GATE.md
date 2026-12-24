# Phase 370 — PES2018 release ZIP + nested CPK source gate

Tanggal: 24 Desember 2026  
Branch: `KeeyX-Update`  
Scanner commit: `26ac77a745fcc13208ce9a909b516b9f8c6f90a4`

## Hasil workflow

Workflow **PES18 release ZIP + nested CPK scan** run #21 (`51570534079`) selesai **SUCCESS**. Workflow menguji pembaca ZIP dan scanner nested CPK, membaca central directory aset rilis dengan HTTP Range, memeriksa CPK yang ditemukan, lalu mengunggah artefak.

- Release yang diperiksa: `leeyx-body-v11`.
- Central-directory inventory: **11/11 ZIP/APK berhasil**, 0 gagal.
- Nama CPK DT10 yang ditemukan: **0**.
- Exact path database pemain yang ditemukan pada metadata ZIP: **0**.

Artefak: `pes2018-release-zip-metadata-inventory`, ID `17762010923`, SHA-256 arsip artefak `ba532dd711542ab5f951e03195d6d007a8e163693b75a53cefd09ecb3c12aeff`.

Hash laporan di dalam artefak:
- `pes18-release-zip-metadata-inventory.json`: `444203a121877c121060643648d1eeaa03aa3cea966ccf2858b09f210552d11c`.
- `pes18-release-nested-cpk-inventory.json`: `e63df9a49c2fbe651b097b38fea015d114c4b3652059f196a770db1256f5132b`.

## Cakupan dan batas nested CPK

Laporan nested CPK berstatus **partial**, bukan complete:

| Pemeriksaan | Hasil |
|---|---:|
| ZIP/APK release assets | 11 |
| CPK members ditemukan | 170 |
| Direktori CPK diparse | 164 |
| Partial | 4 |
| Gagal pada outer member | 0 |
| Dilewati karena batas ukuran | 2 |
| Inner CPK dalam STFS wrapper | 170 |
| Inner CPK parsed / partial / failed | 166 / 2 / 2 |
| Anggaran byte CPK yang dipindai | 750,678,173 |
| Kandidat exact database path | 0 |

Dua member yang dilewati adalah `dt40_all.cpk` dan `dt41_eng_all.cpk` di `pes18_elitevippatch_upd2627_callname.1.zip`, karena batas ukuran per-CPK pada workflow ini. Empat member lain berstatus partial karena metadata TOC tidak memberikan schema direktori file yang dapat divalidasi. Dua inner CPK berstatus gagal pada pemeriksaan wrapper/inner; kegagalan tersebut tidak dihitung sebagai bukti bahwa isi database tidak ada.

**Kesimpulan yang boleh dipakai:** pemindaian central directory mencakup semua 11 ZIP/APK rilis; tidak ditemukan nama DT10 dan tidak ditemukan path database pemain pada CPK yang berhasil diparse.  
**Kesimpulan yang tidak boleh dipakai:** bahwa seluruh isi semua CPK telah diverifikasi tuntas atau database pemain pasti tidak ada di setiap aset. Member yang dilewati/partial tetap unknown.

## Hubungan dengan pencarian database PES2018 Xbox 360

Hasil ini tidak mengubah temuan sebelumnya:

- 12 CPK utama pada release v11 sudah memiliki TOC directory schema yang terurai; dua kandidat path dari domain appearance ada di `dt36_x36.cpk` (`PlayerAppearance.bin` dan `RefereeAppearance.bin`), bukan roster/atribut pemain.
- Audit `content.rar` memvalidasi 36/36 outer STFS package dan kecocokan DpFileList 36/36; 19/36 inner CPK directory sudah terurai penuh, sisanya masih parsial/gagal.
- Belum ada sumber terverifikasi untuk `Player.bin`, `PlayerAssignment.bin`, atau `Team.bin` dari PES2018 Xbox 360.
- Sumber yang masih dicari adalah DT10 platform Xbox 360 (`dt10_x36.cpk`) atau sumber legal setara. Jangan menggantinya dengan `dt10_x64.cpk` PC tanpa crosswalk platform yang dibuktikan. Jangan menyimpulkan player ID, endianness, statistik, atau assignment dari kemiripan nama saja.

## PESDB Release Data Pack

Integrasi Data Pack tetap terpisah dari gap roster PES2018 X360:

- Dataset saat ini: `data/pesdb/VERSION = 0.3.0`.
- CSV berisi **30 baris mapping terverifikasi** dengan header dan skema validator yang ada.
- Validator menguji pasangan `game_player_id + game_player_serial` terhadap roster aplikasi dan nama terhadap `player_names.tsv`; URL/bukti/status juga divalidasi.
- Native unit workflow #2518 (`51570533951`) selesai **SUCCESS**, termasuk native JVM tests, PESDB Release Data Pack tooling tests, debug APK compilation, cloud `.Xsave` validation, syntax check, dan All Rank contract tests.

30 mapping tersebut bukan pengganti database PES2018 Xbox 360 dan tidak boleh dipakai untuk mengarang cross-platform player-ID mapping. GitHub Release `pesdb-data-v0.3.0` terverifikasi **published** pada 24 Desember 2026 pukul 06:02 UTC. Asset `KeeyX-PESDB-Release-Data-Pack.zip` (2,248 byte) dan sidecar SHA-256 sudah terunggah; digest ZIP `d54e6f2cfa9e3fa6e02c82592a9758fb03dcc4eceb4fe170a3cb4c1102b4ea9c`. [Buka release PESDB v0.3.0](https://github.com/keeyx666/Native-Project/releases/tag/pesdb-data-v0.3.0).

## Lanjutan yang aman

1. Dapatkan sumber DT10 Xbox 360 yang sah dan verifikasi identitas/ukuran/hash sebelum parsing.
2. Jalankan pembaca TOC dan validator schema yang sama pada sumber itu; baru ekstrak tabel roster setelah path, ukuran, dan batas datanya terbukti.
3. Pertahankan ID ambigu/endianness sebagai unknown sampai ada cross-check independen.
4. Lanjutkan Data Pack hanya dengan mapping yang punya bukti PESDB dan pasangan ID+serial yang valid.

Tidak ada aset game yang disalin ke production assets oleh workflow ini. UI, navigasi, Music Player, dan branding KeeyX tidak diubah pada fase ini.
