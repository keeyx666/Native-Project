# KeeyX Native — Checkpoint 13 Desember 2026

## Build entry
GitHub Actions workflow aktif: `.github/workflows/build-native.yml` (ada di zip ini).
Jalankan melalui Actions → Build KeeyX Native APK. Hasil artefak diberi nama `KeeyX.apk`.

## Yang sudah ada di source Android Native
- Activity dan Android Views tanpa WebView/Capacitor di `app/src/main`.
- Impor/ekspor `.imlsave` melalui Android Storage Access Framework.
- Repository data Native untuk pemain, skuad, rencana karier, klub/liga, keuangan, transfer, dan kontrak.
- Layar Native awal untuk save manager, daftar/edit dasar pemain, skuad, klub/liga, keuangan, pasar transfer, dan ringkasan kontrak.

## Yang belum selesai
Ini **bukan rilis final dan belum 100% feature parity**. Audio/kaset, pengaturan, tema, bahasa, VIP/PRO, editor pemain lengkap, transaksi transfer/kontrak, dan kesetaraan UI/animasi masih perlu dipindahkan dan diuji.
Belum ada klaim build berhasil atau uji perangkat: lingkungan kerja ini tidak menyediakan Gradle/Android SDK.

## Keamanan dan workflow
- Keystore debug tidak disertakan.
- Workflow lama berbasis Capacitor dipindahkan ke `docs/legacy-workflows/` agar tidak keliru dijalankan untuk APK Native.
- Workflow kode PRO lama disimpan sebagai arsip; pastikan private key hanya berada di GitHub Actions Secrets dan jangan pernah commit file private key.
- `index.html` dipertahankan sebagai baseline referensi, bukan sebagai UI APK Native.
