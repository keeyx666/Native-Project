# Kode VIP offline KeeyX

Aplikasi membuka fitur VIP tanpa internet bila diberi "Kode VIP" yang ditandatangani untuk ID perangkat.

## Cara kerja
- Kode = tanda tangan ECDSA P-256 atas "KEEYX-PRO|<ID perangkat>" (atau "KEEYX-PRO|*" universal),
  opsional dengan "|<detik kedaluwarsa>". Format kode: "<tanda tangan>" atau "<detik>.<tanda tangan>".
- Aplikasi hanya menyimpan KUNCI PUBLIK. Kode dibuat dengan KUNCI PRIVAT yang hanya dimiliki pemilik.
- ID perangkat: Pengaturan > VIP di aplikasi.

## Membuat kode (GitHub Actions)
1. Settings > Secrets and variables > Actions > Secrets: buat `PRO_PRIVATE_KEY` (kunci privat EC P-256
   format PEM). Gunakan kunci privat yang SAMA dengan KeeyX lama agar kode lama tetap berlaku.
2. Jalankan workflow "Buat Kode VIP": isi ID perangkat (atau centang universal), pilih masa berlaku.
3. Kode muncul di ringkasan run. Berikan ke pengguna; mereka memasukkannya di Pengaturan > VIP.

## Bila kunci privat lama hilang
- Buat pasangan baru:
  `openssl ecparam -name prime256v1 -genkey -noout -out pro.pem`
  `openssl ec -in pro.pem -pubout -outform DER | base64 -w0`   (ini kunci publik)
- Simpan isi pro.pem sebagai secret `PRO_PRIVATE_KEY`, dan kunci publik (Base64) sebagai variable
  `KEEYX_PRO_PUBLIC_KEY`, lalu build ulang APK. Kunci publik lama tetap tertanam, jadi kode lama
  masih berlaku berdampingan dengan yang baru.

## Catatan jujur
Pemeriksaan terjadi di aplikasi. APK yang dibongkar/dimodifikasi bisa melewatinya, dan kode yang sudah
disebar tidak bisa dicabut. Untuk produk berbayar, gunakan kode BERMASA BERLAKU (bukan permanen) dan,
bila perlu kontrol penuh, VIP berbasis akun server.
