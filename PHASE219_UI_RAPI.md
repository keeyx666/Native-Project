# Phase 219 — Perapian UI (serealistis mungkin)

## Edit Pemain (CareerScreens)
- Kartu pemain: foto/avatar, nama, chip posisi/umur/negara, lencana overall bertingkat, 4 kotak statistik, ID/serial/level sebagai keterangan kecil.
- Kolom isian 48dp dengan garis fokus warna aksen; Umur/Tinggi/Berat, Negara/Kaki, Overall/CA/PA, Gaji/Kontrak sebaris.
- Spinner ber-panah dan teks dropdown terbaca; "Kunci pemain" berupa baris kartu bertema; slider kemampuan bertema aksen.
- Tombol Kembali/Simpan menempel di dasar layar (fallback ke akhir halaman bila induk bukan FrameLayout).

## Daftar Pemain
- Baris ringkas: nomor punggung, nama satu baris (merah bila cedera), chip, statistik satu baris, lencana overall di kanan.

## Beranda & layar lain (GameScreens, KxUi)
- Pemberitahuan: sudut 14dp, garis tepi warna status, penanda vertikal.
- Pintasan Editor: ikon dalam lingkaran bertint aksen.
- Radius sudut diseragamkan (10–14dp) pada tile, chip, kartu jadwal, latihan, dompet, dan pintasan.
- Efek riak sentuh pada tombol (mati di mode ringan), tombol 44dp, kotak statistik lebih lega, chip filter lebih besar, tinggi baris tabel 52dp.

## Catatan
Belum dibangun/diuji di perangkat: lingkungan kerja tidak punya Gradle/Android SDK. Jalankan workflow build lalu cek visual di HP.

## Autosave sesi (MainActivity)
- Save aktif otomatis ditulis ke `files/autosave/session.json.gz` (penyimpanan privat app) saat app masuk latar belakang/digeser (`onStop`) dan tiap 45 detik selama app terbuka, hanya bila ada perubahan yang belum diekspor.
- Penulisan atomik (file sementara lalu rename), tidak menimpa file .Xsave asli.
- Saat app dibuka lagi tanpa save aktif dan ada autosave: dialog Pulihkan / Nanti / Buang.
- Autosave dihapus setelah ekspor .Xsave berhasil.
- Catatan: autosave berformat gzip JSON tanpa enkripsi, tersimpan di folder privat app (sama seperti cadangan yang sudah ada).
- Belum diuji di perangkat (tidak ada Android SDK di lingkungan kerja).
