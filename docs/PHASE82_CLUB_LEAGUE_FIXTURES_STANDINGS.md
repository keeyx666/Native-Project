# Phase 82 — Klub, Liga, Jadwal & Klasemen Native

## Basis
Diteruskan dari proyek Phase 81 yang diunggah pengguna. UI menggunakan Activity/komponen Android Java; tidak menambahkan WebView untuk modul ini.

## Implementasi yang diaudit
- `NativeClubLeagueRepository` membaca metadata career `my_league_state_v1` dan dunia `iml_world_v1` dari dokumen save aktif.
- Data klub dan peserta kompetisi dibaca berdasarkan ID dari save, bukan daftar contoh yang ditanam di UI.
- Daftar pemain liga difilter berdasarkan keanggotaan klub pada kompetisi.
- Jadwal berikutnya dipilih dari `schedule_v2` dengan mengecek fixture yang belum memiliki catatan pada `played`.
- Klasemen dihitung dari hasil yang tersimpan: main, menang, seri, kalah, gol memasukkan, gol kemasukan, selisih gol, dan poin (3/1/0).
- Urutan klasemen: poin, selisih gol, gol memasukkan, lalu nama klub.
- `MainActivity.showClubLeagueScreen()` menampilkan klub aktif, peserta liga, jadwal berikutnya, dan klasemen hasil perhitungan.
- Pesan UI menyatakan bahwa klasemen adalah hasil dari pertandingan tersimpan, bukan prediksi/live.

## Batasan yang dipertahankan
- Modul ini merupakan pembaca data (read model). Tidak menambahkan editor klub/liga atau simulasi pertandingan baru.
- Hasil pertandingan hanya masuk klasemen jika ada record valid dengan skor non-negatif dan kedua klub termasuk peserta liga.
- Tidak mengubah struktur `.Xsave` atau menghapus data save lama.

## Validasi
- Pemeriksaan statis: file repository, pemanggilan layar dari MainActivity, sumber data save, kalkulasi tabel, dan workflow native ditemukan.
- Build Android dan tes Gradle harus dijalankan melalui GitHub Actions; belum dinyatakan lulus hanya berdasarkan pemeriksaan statis.

## Berkas utama
- `app/src/main/java/com/keey/x/NativeClubLeagueRepository.java`
- `app/src/main/java/com/keey/x/MainActivity.java` (`showClubLeagueScreen`)
