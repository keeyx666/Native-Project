# Phase 232 — Komentator dipindah ke penyimpanan internal aplikasi

- Data Pack Komentator tidak lagi ditulis ke `Download/narracao_origem`; kini ke folder privat aplikasi (`<files>/komentator/`, via `DataPackManager.commentaryFolder`). Tanpa MediaStore, tanpa izin penyimpanan, ikut terhapus saat uninstall.
- Migrasi sekali (`migrateLegacyKomentator`) saat aplikasi dibuka: file milik KeeyX di Download/narracao_origem disalin ke folder baru lalu dihapus dari Download (hanya jika salinan sukses). Bila folder baru kosong, status "Terpasang" direset agar bisa Pasang ulang.
- Konsekuensi: aplikasi lain (mis. mod komentator eFootball/PES) tidak bisa lagi membaca file ini. Pemutar komentator KeeyX membaca dari folder privat.
- Belum dikompilasi/diuji di perangkat (tidak ada Gradle/Android SDK di lingkungan kerja).

## 232b — Tombol Main PES
- Beranda → kartu MAIN BERSAMA: tombol **Main PES** membuka game PES 2018 port (`com.pes2018.port`) lewat launch intent; `<queries>` ditambah di manifest untuk Android 11+.
- Batasan: masuk langsung ke pertandingan PES tidak bisa dipicu dari luar aplikasi; pemain memilih laga di dalam PES.
- Komentator tetap di folder privat KeeyX (keputusan pengguna); PES tidak membacanya.

## 232c — Workflow build disertakan
- `.github/workflows/build-native.yml` ditambahkan: Java 17, Gradle 8.9, Android SDK 35; hasil artefak `KeeyX.apk`.
- Release bila Secrets `KEYSTORE_BASE64` + `KEYSTORE_PASSWORD` (alias `keeyx`, PKCS12) ada; selain itu debug. `app/build.gradle`: `storeType` default pkcs12.
- Belum pernah dijalankan; log error pertama perlu dicek.

## 232d — Papan skor layar laga (potret)
- Masalah (terlihat di screenshot HP potret): tinggi papan skor mengikuti tinggi layar sehingga huruf membengkak, nama klub terpotong di tepi layar, dan teks kejadian ("Melebar: …") terlalu besar.
- `LiveMatchView`/`PlayMatchView`: tinggi papan skor dibatasi lebar layar (`hudHeight`), pil papan skor melebar di potret, nama klub dipotong dengan "…" (`fit`), teks kejadian dikecilkan agar muat (`shrinkToFit`). Lanskap tidak berubah.
- Belum dilihat di perangkat.

## 232e — Foto pemain dari Data Pack
- Sebelumnya foto hanya dibaca dari `files/photos/{idKartu}.png` (diisi lewat Impor pesdb per pemain); foto di dalam Data Pack tidak pernah dilihat, jadi semua pemain tampil sebagai siluet + inisial.
- `PackPhotoIndex`: mendaftar semua gambar di folder Data Pack (kedalaman maks 8) dan mencocokkan deret angka ≥4 digit pada nama file dengan ID kartu (nol di depan dibuang). `PlayerPhotoView` mencoba foto Impor pesdb dulu, lalu foto Data Pack.
- Hanya berfungsi bila pack berisi gambar per pemain yang nama file-nya memuat ID kartu. Layar laga (titik berwarna + nama) tidak memakai foto.
- Tes: `PackPhotoIndexTest` lulus lewat JDK; selebihnya belum dikompilasi untuk Android.
