# KeeyX - rotasi signing key

Workflow `Build KeeyX Native Signed Update` kini mendukung bootstrap key baru. Jika keempat secret signing kosong, workflow membuat key baru dan mengunggah artifact privat `KeeyX-NEW-SIGNING-KEY-SETUP-PRIVATE` (retensi 1 hari). Artifact tersebut berisi file JKS dan `GITHUB-SECRETS.txt`.

Setelah bootstrap pertama berhasil:
1. Unduh artifact privat tersebut dari tab Actions.
2. Buka `GITHUB-SECRETS.txt` secara lokal dan masukkan empat nilainya ke Settings > Secrets and variables > Actions: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
3. Jangan commit file JKS atau file secrets ke repository dan jangan bagikan artifact.
4. Hapus artifact bootstrap setelah secrets tersimpan.
5. Semua update berikutnya harus menggunakan keystore yang sama. Jangan buat key baru lagi untuk setiap rilis.

PENTING: APK yang ditandatangani dengan key baru tidak dapat dipasang sebagai pembaruan di atas aplikasi yang ditandatangani key lama. Untuk pindah ke key baru, hapus aplikasi lama dahulu (data lokal dapat ikut terhapus) atau gunakan Android Play App Signing key-upgrade resmi jika tersedia. Simpan backup save `.Xsave` sebelum instalasi.
