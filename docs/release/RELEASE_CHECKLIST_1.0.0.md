# Checklist rilis KeeyX 1.0.0

## Sebelum build
- [x] versionName 1.0.0, versionCode 10003 (default build.gradle & workflow) — kode TIDAK boleh lebih kecil dari build yang sudah terpasang (10001/10002).
- [x] Semua kode utama lolos kompilasi (javac + stub), 189/189 tes JVM lolos (42 kelas).
- [ ] Secrets GitHub terisi: KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD, PRO_PRIVATE_KEY,
      KEEYX_DATA_PASSWORD (opsional), KEEYX_KOMENTATOR_PASSWORD, KEEYX_MOD_PASSWORD (opsional).
- [ ] Upload KeeyX.zip LENGKAP + workflow dari luar zip (folder .github di DALAM zip adalah salinan lama, diabaikan Actions).

## Uji di HP (minimal 1 HP kentang + 1 HP menengah)
- [ ] Intro KeeyX.Corp (potret & lanskap), layar "Yang baru" muncul sekali.
- [ ] Buka .Xsave, edit pemain, ekspor, buka lagi (data tetap).
- [ ] Lewati / Tonton / Main sendiri + laporan laga; taktik & pergantian.
- [ ] Tanding lokal 2 HP (hotspot).
- [ ] Data Pack & komentator (tautan utama + cadangan).
- [ ] Mod PES: pilih folder, pasang Mini Patch + 1 manajer, cek di port.
- [ ] Tema warna bebas + preset; bahasa Inggris (ubah bahasa HP).
- [ ] Mode HP kentang & frame rate.
- [ ] Musik latar + equalizer.

## Setelah lolos
- [ ] Tag rilis v1.0.0 di GitHub, simpan APK + R8 mapping (artifact privat).
