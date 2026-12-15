# Phase 208 — Data pack tersembunyi + fallback utama/alternatif

File baru (app/src/main/java/com/keey/x/):
- PrivateStore.java — folder privat files/data dan files/komentator (tidak terlihat di file manager).
- DataPackConfig.java — link utama [0] dan alternatif [1] untuk data dan komentator.
- LinkResolver.java — ubah halaman Gofile/MediaFire jadi link unduhan langsung.
- DataPackDownloader.java — unduh, cek ZIP, ekstrak aman, coba alternatif jika utama gagal.

Pemakaian (thread latar):
  new Thread(() -> {
      DataPackDownloader.downloadData(ctx, msg -> { /* update UI via runOnUiThread */ });
      DataPackDownloader.downloadKomentator(ctx, null);
  }).start();

Catatan:
- Hanya ZIP. Link data pertama bernama content.rar -> ubah ke ZIP, atau tambahkan pustaka RAR.
- Resolver Gofile/MediaFire bergantung pada format situs, bisa rusak jika situs berubah.
- Butuh izin INTERNET di AndroidManifest.xml.
- Folder internal bukan enkripsi.
