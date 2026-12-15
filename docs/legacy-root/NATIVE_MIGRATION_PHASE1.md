# KeeyX Native — Fondasi Android (belum rilis)

## Yang dibuat pada tahap ini
- Proyek Android Gradle mandiri dengan namespace/applicationId `com.x.keeyx2`.
- `MainActivity` Android Java sebagai launcher, bukan Capacitor `BridgeActivity`.
- Manifest dan tema Android native.
- Workflow GitHub Actions `build-native.yml` untuk menghasilkan artefak `KeeyX.apk`.
- Source codec dan repository save dipindahkan ke source set aplikasi Android:
  `SaveFileCodec`, `NativeSaveRepository`, `NativeSquadRepository`, `NativeCareerPlanRepository`,
  `NativePlayerEditorRepository`, `NativeClubLeagueRepository`, `NativeFinanceRepository`,
  `NativeContractRepository`, `NativeTransferRepository`.

## Batasan penting
- Ini baru fondasi migrasi, bukan APK pengganti KeeyX lama.
- Launcher native saat ini menampilkan status migrasi dan daftar modul, bukan fitur-fitur produksi.
- Komponen UI Java lama belum dimasukkan ke source set karena masih mengandalkan WebView/JavaScript bridge.
- `MusicService`, `VolumeService`, `NativePlayer`, dan panel popup belum diport ke arsitektur native mandiri.
- Belum ada hasil build Gradle atau uji perangkat pada lingkungan ini.
- Workflow native hanya menghasilkan APK fondasi; jangan dipublikasikan sebagai versi final.

## Syarat tahap selanjutnya
1. Port layar dan navigasi dengan komponen Android View/Activity/Fragment tanpa WebView.
2. Sambungkan repository save ke UI dan uji import/export `.imlsave`.
3. Port audio menjadi layanan Android tanpa `JavascriptInterface`.
4. Migrasikan fitur lain dan lakukan regresi terhadap perilaku versi lama.
5. Baru setelah seluruh fitur lulus, ganti workflow lama sebagai jalur rilis.
