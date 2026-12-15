# KeeyX Audio Route & Focus Patch — Phase 139

## Perubahan
- Memakai satu instance `OnAudioFocusChangeListener` yang stabil untuk request dan abandon audio focus.
- Memperbaiki abandon audio focus pada Android versi sebelum API 26 agar memakai listener yang sama, bukan `null`.
- Mendaftarkan `AudioDeviceCallback` pada API 23+ untuk mendeteksi perangkat output yang ditambahkan/dilepas.
- Saat rute output berubah, service menyinkronkan ulang level volume MediaPlayer dan memperbarui notifikasi.
- Tidak memanggil `setSpeakerphoneOn`, tidak mengubah `MODE_IN_COMMUNICATION`, dan tidak mengambil alih rute panggilan. Pemilihan output tetap milik Android.
- Tidak menambahkan `READ_PHONE_STATE`; status panggilan tidak dibaca langsung. Interupsi media ditangani melalui audio focus.

## Batas verifikasi
- Pemeriksaan statis source selesai.
- Belum dikompilasi dengan Android SDK/Gradle dan belum diuji pada perangkat fisik atau Bluetooth.
- `AudioDeviceCallback` hanya mengamati perubahan rute; tidak menjamin headset/speaker Bluetooth tertentu dipilih oleh sistem.
- Pemulihan otomatis setelah panggilan bergantung pada Android mengirim `AUDIOFOCUS_GAIN` setelah interupsi.
