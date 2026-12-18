# Phase 42A — Autosave Background I/O

## Perubahan
- Autosave tidak lagi melakukan kompresi GZIP, penulisan file, atau `FileDescriptor.sync()` pada main/UI thread.
- Snapshot JSON diambil di main thread agar `JSONObject` tidak dibaca bersamaan dengan mutasi repository.
- GZIP, write, flush, dan fsync dijalankan pada satu single-thread executor berprioritas sedikit lebih rendah.
- Penggantian file memakai atomic move pada direktori yang sama, dengan fallback replace bila atomic move tidak didukung.
- Permintaan autosave digabungkan: satu autosave aktif pada satu waktu; tick berikutnya mencoba lagi jika masih ada perubahan.
- Generasi autosave mencegah pekerjaan lama menimpa file setelah pengguna mengekspor atau membuang autosave.
- File `.Xsave` sumber, password, format ekspor, tema, dan fitur UI tidak diubah.

## Batasan dan validasi
- Serialisasi snapshot JSON masih dilakukan di main thread untuk menjaga konsistensi data; kompresi dan I/O disk yang berat dipindahkan ke worker.
- Ini adalah perubahan source. Gradle build dan benchmark perangkat belum dapat dijalankan di lingkungan ini karena Gradle/Gradle Wrapper tidak tersedia.
- Perlu uji perangkat pada save besar: buka karier, lakukan perubahan, tunggu autosave 45 detik, pindah aplikasi (onStop), pulihkan autosave, ekspor `.Xsave`, lalu pastikan file autosave lama tidak muncul kembali.
