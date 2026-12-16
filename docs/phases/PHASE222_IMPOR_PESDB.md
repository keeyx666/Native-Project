# Phase 222 — Impor pemain dari pesdb

- Layar Edit Pemain: bagian "IMPOR DARI PESDB" (tempel link/teks -> dialog ringkasan -> isi form -> Simpan).
- Diisi: tinggi, berat, negara, kaki, posisi utama + tambahan, gaya bermain, skill, kemampuan (#14-40), overall.
- TIDAK diubah: nama pemain, ID kartu di save. Skill yang belum ada di GameData.SKILL_NAMES dilewati dan dilaporkan.
- Foto: gambar kartu dari pesdb.net (versi terbesar di halaman, cadangan assets/img/card/f{ID}.png) -> files/photos/{idKartuGame}.png.
- PlayerPhotoView: reload(), TARGET_PX 640, cache dibatasi per byte.
- File baru: PesdbTables (dihasilkan dari index.html), PesdbParser, PesdbFetcher, PesdbPlan, PlayerPhotoFetcher.
- Hanya https ke pesdb.net; ukuran halaman <=3 MB, gambar <=8 MB.
- Sudah diuji di JVM (parser, rencana penerapan, pemilihan gambar). BELUM dibangun/diuji di perangkat:
  unduhan pesdb nyata dan tampilan layar Edit Pemain.
