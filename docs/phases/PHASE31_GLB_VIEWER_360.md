# Phase 31 – GLB Viewer 360°

- Menambahkan `KxGlbViewerActivity` berbasis WebView + Three.js GLTFLoader.
- Model GLB dibaca dari aset lokal aplikasi; renderer menyediakan orbit drag, zoom, pencahayaan, dan penyesuaian skala.
- Tombol `Buka Preview GLB 360°` ditambahkan pada panel penampilan pemain.
- Pemain outfield menggunakan Hernan Crespo sebagai model referensi; kiper menggunakan Kevin karena belum ada aset kiper terpisah yang dikonfirmasi.
- Three.js dimuat dari CDN, sehingga koneksi internet diperlukan untuk library renderer. GLB tetap lokal.
- Belum menjalankan Gradle build atau uji perangkat. Kemiripan model dengan identitas pemain dan animasi belum diklaim.
