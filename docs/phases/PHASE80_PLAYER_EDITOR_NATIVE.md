# Phase 80 — Pemain & Editor Native

## Perubahan
- Daftar pemain membaca seluruh baris `gameplayers` dari save aktif; batas tampilan 250 pemain dihapus.
- Ringkasan setiap pemain menampilkan OVR, nomor punggung jika tersedia, ID posisi, dan card.
- Editor native mempertahankan edit nama, overall, nomor punggung, posisi, profil fisik, dan status kunci.
- Editor menambahkan input untuk slot atribut sumber 14–40 kecuali slot 33 (form), tanpa mengarang nama semantik atribut yang belum terpetakan.
- Perubahan atribut divalidasi sebagai satu batch dan memperbarui baseline career-plan yang tersedia.
- Ditambahkan pengujian repository untuk edit profil, validasi batch atomik, dan persistensi setelah ekspor/impor `.Xsave` terenkripsi.

## Batasan yang disengaja
- Penambahan/penghapusan pemain belum diaktifkan. Skema identitas, sumber akuisisi, dan referensi skuad perlu dipetakan terlebih dahulu agar operasi tersebut tidak membuat ID duplikat atau referensi yatim.
- Nilai OVR tetap disimpan sesuai field `_overall`; aplikasi tidak menghitung ulang OVR karena rumus resmi game tidak tersedia di modul ini.
- Indeks atribut ditampilkan sebagai indeks data asli, bukan nama kemampuan yang belum terverifikasi.

## Verifikasi
- Pemeriksaan source dan workflow dilakukan pada paket.
- Android JVM tests dan APK build harus dijalankan di GitHub Actions; lingkungan pengerjaan ini tidak memiliki Gradle/Android SDK untuk mengklaim hasil build.
