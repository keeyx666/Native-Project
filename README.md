# KeeyX Native Android (checkpoint)

Proyek Android Java mandiri. Folder `app/` adalah source APK Native aktif.
Folder `baseline/legacy-hybrid/` menyimpan source hybrid lama sebagai referensi dan tidak dipakai dalam build Native.

## Upload ke GitHub
1. Ekstrak ZIP ini.
2. Masuk ke folder hasil ekstrak `KeeyX_Native_Checkpoint`.
3. Upload **isi folder tersebut** ke root repository GitHub (bukan folder pembungkusnya).
4. Buka tab **Actions** → **Build KeeyX Native APK** → **Run workflow**.
5. Isi versi, misalnya `1.0.0`, lalu jalankan.
6. Jika sukses, unduh artifact `KeeyX-Native-1.0.0`; di dalamnya ada `KeeyX.apk`.

## Status
Ini checkpoint migrasi, bukan rilis final. Native save manager dan beberapa layar data sudah ada, tetapi seluruh UI/fitur lama belum dipindahkan. Audio/kaset, settings/theme/language, VIP/PRO, dan pengujian perangkat masih perlu diselesaikan.

## Keamanan
Jangan commit keystore produksi, password, token pembayaran, atau private key. Simpan rahasia hanya di GitHub Actions Secrets / server yang sesuai.

## Build update KeeyX Native

Gunakan workflow **Build KeeyX Native Update** di GitHub Actions. Tambahkan repository secrets `KEYSTORE_BASE64` dan `KEYSTORE_PASSWORD` terlebih dahulu. Workflow menghasilkan release APK versi default 1.0.1 dengan application ID `com.x.keeyx2.nativeapp`, lalu menandatangani APK menggunakan keystore persisten. Bandingkan SHA-256 sertifikat APK hasil build dengan sertifikat APK yang terpasang sebelum menginstal agar update tanpa uninstall dapat dilakukan.


## Identitas Android
- Application ID / package: `com.x.keeyx2`
- Nama file APK release: `KeeyX.apk`
- Minimum Android: 8.0 (API 26)
