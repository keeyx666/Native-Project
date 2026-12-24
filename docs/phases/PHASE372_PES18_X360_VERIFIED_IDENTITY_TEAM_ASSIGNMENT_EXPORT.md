# Phase 372 — PES2018 X360 EDIT identity, Team and roster assignment export

Tanggal: 24 Desember 2026
Branch: KeeyX-Update

## Hasil yang diselesaikan

Parser X360 EDIT sekarang mengindeks tiga tabel dalam satu snapshot save:
1. Player identity (ID field mentah, nama, shirt name, dan appearance reference).
2. Team identity (ID, nama, short name).
3. 32-slot team roster assignment (Team ID, Player ID, slot, shirt number).

Perubahan implementasi:
- a84eb5b2550ff1720205ec883fa116e373effcfc — parser Team dan team-roster X360.
- 819a7afeb55e8e6e562d698f51e7f131e855b16a — tes Team dan assignment.
- fc0ff2f538aec292aded601c5dbfe475e187d24c — validasi byte order terhadap PlayerAppearance sebagai key index subset.
- 64a18479e6c3e0aa9fbed9045bcf29dfae7a4739 — tes coverage appearance parsial.
- 1f6b56ed011ae02abbf9ffa15d35af7d12db536a — targeted asset extraction menjadi manual.
- 9c3a7d35ba994b69e03fd29e8dcac9408d55e46f dan c4c57de63ed232beeb96b7a808d79c1837581037 — koreksi fixture endian dan save lengkap.
- d1d9eb90552bf201766c24f30746c3c4da58716b — koreksi fixture positif cross-check.

PES18 Parser Regression run #30 (51575818528) **SUCCESS**. Native unit tests run #2547 (51575818485) **SUCCESS**, mencakup JVM tests, PESDB tooling tests, debug APK compile, Cloud .Xsave validation, backend syntax, dan All Rank contract tests.

## Snapshot sumber yang diekspor

File: `pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin` dari asset ZIP Release `leeyx-body-v11`.

- Size: 5,203,344 bytes
- SHA-256: `be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078`
- Header: 0x7C
- Player count: 19,315
- Team count: 599

File `data.bin` lain yang berada di dalam STFS save pada `content.rar` mempunyai SHA-256 berbeda `46c74d001c93d086c283e910b399b8eae3bf7e77deee14acb27f0d5c0373ab3b`. Kedua snapshot tidak diperlakukan identik hanya karena ukuran dan header count-nya sama. Ekspor pada paket Phase 372 secara eksplisit berasal dari ZIP snapshot dengan hash `be219...`.

## Validasi Player ID byte order

Cross-check menggunakan `PlayerAppearance.bin` dari `dt36_x36.cpk` yang diverifikasi terhadap pinned Release manifest:
- dt36 size: 1,720,875,070 bytes
- dt36 SHA-256: `182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347`
- PlayerAppearance: 797,400 bytes = 13,290 record × 60 bytes.
- PlayerAppearance key unik, nonzero dan strictly increasing.

Hasil:
- BE candidate dari EDIT: 19,315 ID unik dan strictly increasing; overlap tepat 12,026 / 13,290 appearance key (**90.4891%**).
- LE candidate: 19,315 ID unik tetapi tidak strictly increasing; overlap **0**.
- Cross-check memilih **big_endian** untuk ID field pada snapshot X360 EDIT ini.
- 1,264 appearance keys tidak ada pada roster EDIT; 7,289 roster IDs tidak mempunyai key pada PlayerAppearance. Nilai yang tidak cocok tetap tidak dipetakan. PlayerAppearance adalah appearance-key index/subset, bukan daftar lengkap pemain.

## Hasil Team dan assignment

Team table:
- Offset: `0x3C3E5C`
- Record size: `0x1E0` (480 bytes)
- Record count: **599**
- BE Team ID: 599 unik dan strictly increasing.
- Team name nonempty: **599/599**
- Short name nonempty: **599/599**

Team roster table:
- Offset: `0x46FF54`
- Record size: `0xA4` (164 bytes)
- Records: **599**
- Slots per Team: **32**
- Roster Team IDs cocok raw-byte dengan Team table: **599/599**
- Nonzero player assignment slots: **15,352**
- Player references yang cocok dengan Player table: **15,352/15,352**
- Unmatched/orphan player references: **0**
- Duplicate player slots di dalam Team yang sama: **0**
- Unique assigned players: **14,253**
- Player IDs yang muncul di lebih dari satu team roster: **1,099** (ditampilkan apa adanya, tidak diberi interpretasi klub/transfer).
- Player records yang tidak muncul dalam roster slots: **5,062**. Statusnya tidak ditebak sebagai free agent atau kategori lain.

Tactics/formation section mulai pada offset `0x488B74`; section itu belum didekode.

## Ekspor yang dibuat

ZIP lokal yang disusun dari sumber di atas:
`KeeyX-PES18-X360-Verified-Identity-Pack.zip`

Isi:
- `pes18-x360-players-verified.csv` — 19,315 identity rows, ID BE tervalidasi untuk snapshot ini, flag appearance-key match.
- `pes18-x360-teams-verified.csv` — 599 Team records.
- `pes18-x360-team-player-assignments.csv` — 15,352 nonzero roster assignments.
- `dt36-player-appearance-index.csv` — 13,290 appearance keys sebagai sumber cross-check.
- `validation-summary.json` — file hashes, offset/stride, counts, assertions dan limitations.
- `README.txt` — pemakaian dan batas validasi.

Paket ini bukan asset Android production dan tidak menggantikan source game DT10.

## Status audit seluruh 36 CPK

PES2018 Extra Release Asset Audit run #70 (51572833246) **SUCCESS** untuk seluruh job. Artifact final `pes2018-extra-release-assets-audit` ID `17763352349` tersedia; size 183,193,911 bytes.

Audit:
- 7/7 volume RAR berhasil diverifikasi; reassembly archive lulus.
- Outer CPK packages: **36/36** extracted and CRC-verified.
- STFS packages: **36/36** verified.
- Total extracted bytes: **14,897,516,544**.
- Inner CPK directory status: **16 parsed, 19 partial, 1 failed**.
- Database path candidates pada TOC yang tervalidasi: **0**.
- DpFileList: **36 active entries**, tanpa duplicate names; exact join ke package: **36/36**, tidak ada nama hilang atau package tak direferensikan.
- Model probe: 3,592 raw candidate files / 113,694,966 bytes; 113 dari 120 MODEL v19 structural checks validated. Probe tersebut belum membuktikan torso/character rig: torso candidates 0.
- FMDL mesh decode dan FTEX payload decode tetap belum tersedia pada laporan tersebut.
- APK diperiksa secara struktural saja; tidak dipasang atau dieksekusi.

Status inner CPK tetap partial. TOC yang belum tervalidasi adalah unknown, bukan bukti bahwa file database tidak ada. Tidak ada `Player.bin`, `PlayerAssignment.bin`, atau `Team.bin` yang berhasil ditemukan pada TOC yang dapat divalidasi.

## Batas yang masih terbuka

1. Ini adalah snapshot identitas + Team + roster assignments dari EDIT X360, bukan ekspor lengkap game database DT10.
2. Player stats/attributes, positions, skills, weak foot, play style, appearance customization, team tactics dan formations belum didekode/diuji terhadap ekspor X360 acuan independen.
3. DT10 X360 `dt10_x36.cpk` dan payload database asli `Player.bin`, `PlayerAssignment.bin`, `Team.bin` belum ditemukan dalam sumber yang diverifikasi.
4. TOC parsial/gagal dari 20 CPK tetap menjadi ruang pencarian; jangan mempromosikan nama yang ditebak menjadi path database.
5. PESDB Release Data Pack v0.3.0 tetap release terpisah berisi 30 mapping terverifikasi; tidak dipakai untuk mengisi ID PES2018 X360 yang hilang.

## Workflow dan pelestarian aplikasi

- PES18 Parser Regression digunakan untuk validasi parser setiap perubahan.
- Extra Release Asset Audit (scan RAR multi-gigabyte) dan Targeted Patch Asset Audit kini manual dispatch agar perubahan parser tidak mengunduh ulang aset besar tanpa alasan.
- Tidak ada perubahan pada production assets dari fase ini.
- UI, navigasi, Music Player dan branding dipertahankan:
  - Three Worlds, One Universe
  - Your Football, Your Control.

**Kesimpulan:** snapshot EDIT X360 kini memiliki ekspor ID pemain, Team, dan team-roster assignment yang tervalidasi silang. Database DT10/atribut lengkap masih belum dapat dinyatakan selesai karena sumber dan skema payload-nya belum ditemukan/tervalidasi.
