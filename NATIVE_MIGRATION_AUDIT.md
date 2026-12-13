# KeeyX Native — Audit Migrasi APK yang Ada

Tanggal audit: 13 Desember 2026

## Sasaran yang dikunci
Migrasikan **aplikasi KeeyX yang sudah ada** menjadi APK Android Native Java. Ini bukan aplikasi baru dan bukan sekadar menambahkan kelas Java. Semua fitur, alur, tema, branding, dan perilaku yang ada harus dipertahankan. Target akhir: satu ZIP sumber siap build dan APK bernama `KeeyX.apk`.

## Temuan dari proyek saat ini

### Build saat ini masih WebView/Capacitor
- `package.json` masih memuat `@capacitor/android`, `@capacitor/cli`, `@capacitor/core`, filesystem, dan share.
- Workflow `build-apk.yml` menyalin `index.html` ke `www/index.html`, menjalankan `npm install`, dan `npx cap add android`.
- Workflow menghasilkan `MainActivity` yang mewarisi `com.getcapacitor.BridgeActivity`.
- Workflow memakai `BridgeWebViewClient` dan `WebView`.
- Folder proyek `android/` tidak tersedia di source root; proyek Android dibuat saat workflow berjalan.

Kesimpulan: APK yang dibangun oleh workflow sekarang belum menjadi aplikasi 100% Native. Menyalin atau menambahkan Java View saja tidak menghilangkan WebView.

### Beban UI/fitur di HTML
Pemeriksaan `index.html` menemukan:
- 7.352.438 byte HTML/JavaScript/CSS.
- 41 tag script.
- 66 tag style.
- 302 atribut ID (298 ID unik).
- 32 inline event handler.
- 565 deklarasi fungsi bernama (473 nama fungsi unik).

Angka ini menunjukkan bahwa UI dan logika aplikasi masih memiliki ketergantungan besar pada halaman web. Semua perilaku penting perlu dipetakan dan dipindahkan, bukan dihapus.

### Kelas Java yang masih terikat ke WebView/JavaScript
Dari file Java yang ada, 24 kelas masih menyebut `WebView` dan/atau `JavascriptInterface`, termasuk:
- `AppPanel`, `MusicService`, `NativeCards`, `NativeCassette`, `NativeFooter`, `NativeHeader`
- `NativeList`, `NativeMenu`, `NativePitch`, `NativePlayer`, `NativeProDialog`, `NativePromo`
- `NativeSheetBar`, `NativeSplash`, `NativeTabBar`, `NativeToast`, `NativeToolbar`, `NativeWelcome`, `NativeXi`
- `PopPanel`, `ProBridge`, `SettingsPanel`, `VolumeBridge`

Sebagian kelas memang menggambar Android View, tetapi masih menerima data/geometri/perintah dari halaman web. Itu berarti komponen tersebut belum mandiri sebagai UI Native.

## Strategi migrasi yang aman

1. **Bekukan baseline KeeyX saat ini.** Jangan menghapus HTML atau JavaScript sebelum semua fitur dan alur memiliki pengganti Native yang sudah diuji.
2. **Buat inventaris fitur dan kontrak data.** Petakan setiap layar, tombol, popup, pengaturan, musik, file/save, PRO/VIP, serta alur klub/pemain ke perilaku sumber yang benar.
3. **Bangun shell Android Native Java.** Activity, lifecycle, navigation, theme, permission, file picker, dan persistence tanpa `BridgeActivity`/WebView.
4. **Port layar bertahap.** Gunakan kelas View Java yang sudah ada bila benar-benar mandiri; refactor semua ketergantungan WebView/JS bridge menjadi model dan callback Java.
5. **Port logika aplikasi.** Pindahkan fungsi inti dari JavaScript ke repository/service Java dan uji terhadap fixture save salinan.
6. **Migrasikan audio dan popup.** Pastikan lifecycle, audio focus, headset/Bluetooth, kontrol notifikasi, volume, dan transisi lagu tetap berfungsi tanpa JS bridge.
7. **Ganti workflow build.** Bangun Gradle Android Native langsung; jangan menjalankan `npx cap add android`, jangan membuat `www`, dan jangan memasukkan WebView sebagai UI.
8. **Regresi fitur dan build APK.** Bandingkan semua alur dengan baseline sebelum menyatakan selesai.

## Batasan yang belum boleh diklaim
- Belum ada build Android Native mandiri yang berhasil dijalankan.
- Belum semua layar dan logika aplikasi dipindahkan dari HTML/JavaScript ke Java.
- Belum semua bridge WebView dilepas.
- Belum dilakukan pengujian APK di perangkat.
- Karena itu proyek belum boleh disebut 100% Native atau final.

## Aturan perlindungan fitur
- Jangan menghapus fitur hanya karena belum dipindahkan.
- Jangan mengubah struktur save tanpa bukti dari file sumber/fixture.
- Jangan melakukan transaksi save yang belum memiliki kontrak lengkap dan tes round-trip.
- Setiap fase harus tetap membawa seluruh baseline dan perubahan fase sebelumnya.
- ZIP final baru dibuat setelah build dan pengujian integrasi selesai.
