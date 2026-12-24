# KeeyX PESDB Release Data Pack

## Tujuan dan alur

Data mapping pemain diperbarui secara terpisah dari APK. Alurnya:

1. Kurator mengisi `data/pesdb/mappings.csv` dari identitas pemain yang benar-benar dapat diverifikasi.
2. `tools/pesdb_release_pack.py` memvalidasi ID, pasangan identitas internal, URL sumber PESDB, bukti, status verifikasi, tanggal, dan foto opsional.
3. GitHub Actions membangun ZIP ber-versi dan menerbitkannya sebagai GitHub Release bertag `pesdb-data-vX.Y.Z`.
4. Keeyx Native membaca daftar Releases, memilih versi stabil tertinggi, memvalidasi manifest/checksum dan identitas mapping, lalu memasangnya ke folder privat aplikasi.
5. Saat avatar karier dimuat, aplikasi menggunakan mapping hanya jika ID pemain internal **dan serial** cocok. Identitas eksplisit `_pesdb_card_id` yang sudah tersimpan di `.Xsave` tetap menjadi prioritas.

Pembaruan data tidak memerlukan build APK baru. Pengguna membuka **Pengaturan → Data Pack → PESDB Release Data Pack** lalu menekan **Perbarui / pasang**. Tindakan itu mengambil versi stabil terbaru dari GitHub Releases.

## CSV sumber

File: `data/pesdb/mappings.csv`. Header wajib:

| Kolom | Aturan |
|---|---|
| `game_player_id` | ID pemain internal dari `gameplayers` (1–20 digit). Bukan PESDB ID. |
| `game_player_serial` | Serial baris pemain dari save (integer non-negatif). Dipakai bersama ID internal untuk mencegah salah cocok. |
| `pesdb_card_id` | ID kartu PESDB (4–18 digit). |
| `player_name` | Nama pemain yang sudah dicocokkan. |
| `source_url` | URL HTTPS halaman pemain di `pesdb.net`, harus memuat ID kartu yang sama. |
| `evidence` | Catatan alasan identitas dinyatakan cocok, minimal 12 karakter. |
| `verification_status` | Harus persis `verified`; kandidat tidak boleh masuk release. |
| `verified_at` | Tanggal `YYYY-MM-DD`. |

Satu pasangan `game_player_id + game_player_serial` hanya boleh muncul sekali. Satu `pesdb_card_id` juga hanya boleh digunakan satu kali di satu dataset. Perubahan nama atau kemiripan nama saja tidak cukup menjadi bukti. Cocokkan setidaknya informasi identitas yang relevan pada sumber (misalnya nama, klub/riwayat, posisi, dan konteks edisi kartu). Jangan menebak ID.

Saat membangun release melalui CLI, generator juga mencocokkan setiap pasangan ID + serial terhadap `app/src/main/assets/players/squad_registry.json` dan mencocokkan `player_name` terhadap `app/src/main/assets/player_names.tsv`. Kedua file tersebut menjadi default `--roster-json` dan `--player-names-tsv`; keduanya harus tersedia dan lolos validasi. Pemeriksaan silang ini mencegah baris dari roster lain atau serial yang keliru masuk ke paket. Pemeriksaan ini **bukan** pengganti verifikasi halaman PESDB oleh kurator: nama yang cocok tidak dengan sendirinya membuktikan kartu PESDB yang benar.

Contoh berikut hanya format, **bukan mapping produksi**:

```csv
game_player_id,game_player_serial,pesdb_card_id,player_name,source_url,evidence,verification_status,verified_at
12345,7,123456,Example Player,https://pesdb.net/efootball/players/example-123456,"Nama dan klub cocok pada halaman pemain PESDB.",verified,2026-12-24
```

**Status kurasi (24 Desember 2026):** CSV produksi sekarang berisi 30 mapping terverifikasi. Sepuluh mapping awal dan dua batch lanjutan yang masing-masing berisi sepuluh mapping telah dicocokkan dengan pasangan ID + serial pada `squad_registry.json`, nama pada `player_names.tsv`, serta halaman pemain kanonis PESDB. Terdapat 551 irisan baris ID/nama antara `player_names.tsv` dan `squad_registry.json`; irisan itu tetap merupakan kandidat, bukan otomatis 551 mapping terverifikasi. Kandidat lain tidak dipublikasikan sebelum halaman PESDB dan identitasnya diperiksa satu per satu.

## Format release

Asset tetap: `KeeyX-PESDB-Release-Data-Pack.zip`.

Isi ZIP:

```text
pesdb/
  manifest.json
  mappings.json
  photos/                 # opsional
    <pesdb_card_id>.png
```

`manifest.json` menyimpan schema version, versi dataset, jumlah mapping, SHA-256 `mappings.json`, dan daftar checksum foto. `mappings.json` mengelang schema version/versi dataset dan menyimpan daftar mapping. Nama foto harus berupa ID PESDB terpetakan dan ekstensi gambar harus sesuai signature berkas; setiap foto maksimal 8 MiB.

Aplikasi menolak ZIP dengan path di luar `pesdb/`, file tak dikenal, mapping duplikat/tidak terverifikasi, URL sumber yang tidak cocok, jumlah tidak sinkron, atau checksum yang gagal. Format schema saat ini `1`; perubahan kontrak memerlukan bump schema dan kompatibilitas aplikasi.

## Menerbitkan release

- Naikkan `data/pesdb/VERSION` (SemVer stabil `X.Y.Z`) setiap kali menerbitkan dataset baru. Tag tidak boleh dipakai ulang.
- Tambahkan hanya mapping yang sudah diverifikasi ke CSV. Foto bersifat opsional dan harus dinamai `<pesdb_card_id>.png`, `.jpg`, `.jpeg`, atau `.webp` di `data/pesdb/photos/`.
- Push perubahan dataset ke branch `KeeyX-Update`. Workflow `PESDB Release Data Pack` memvalidasi data, membuat ZIP, lalu mengunggah ZIP dan checksum sebagai GitHub Release. Workflow menolak branch selain `KeeyX-Update` dan tidak mengubah `main`.
- Release PESDB tidak ditandai sebagai global “latest”, agar tidak mengganggu release APK/proyek lain. Aplikasi memilih versi tertinggi hanya dari tag `pesdb-data-v*`.

Perintah lokal untuk memvalidasi generator:

```bash
python3 -m unittest tools.pesdb_tests.test_pesdb_release_pack
python3 tools/pesdb_release_pack.py --version 0.3.0
```

Perintah kedua membangun ZIP hanya jika mapping terverifikasi, pasangan ID + serial, dan nama roster lolos pemeriksaan silang. Dataset kosong atau identitas yang tidak cocok akan ditolak.

## Batasan dan jaminan

Validasi otomatis membuktikan format, keunikan, URL host/ID, status yang dicatat kurator, kecocokan pasangan ID + serial ke roster sumber, kecocokan nama ke TSV, dan integritas file. Validasi otomatis **tidak** dapat membuktikan bahwa manusia benar-benar memilih kartu PESDB yang tepat. Keakuratan identitas tetap tanggung jawab proses kurasi dan bukti yang dicatat. KeeyX Native tidak mengubah `.Xsave` saat memakai mapping pack; mapping hanya menjadi fallback foto untuk identitas internal + serial yang cocok. Nilai `_pesdb_card_id` eksplisit pada save lebih diutamakan.
