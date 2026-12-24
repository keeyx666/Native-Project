# Pasang server KeeyX di VPS

Server ini dipakai untuk **login akun, match online + rank, dan pembayaran VIP otomatis (Midtrans)**.
Satu server untuk semuanya.

## Cara kerja sistemnya

```
HP pemain (KeeyX)  ──HTTPS──>  https://api.domainmu.com  (Caddy, sertifikat otomatis)
                                     │
                                     ▼
                               API KeeyX (Node, Docker)  ──>  PostgreSQL (Docker)
                                     ▲
Midtrans (QRIS, e-wallet, VA) ─webhook┘
```

- **Login**: email + kode OTP (dikirim lewat SMTP) atau Google.
- **Match online**: kedua HP masuk antrean di server, server memasangkan lawan, laga dihitung
  sama persis di kedua HP lalu hasilnya dicocokkan server (beda = laga dibatalkan). Rank pemain disimpan
  di database. Kekuatan pemain memakai nilai asli (editan tidak berlaku).
- **VIP otomatis**: paket VIP dapat dibayar langsung melalui checkout Midtrans; server memverifikasi statusnya.
- **Wallet top-up manual**: pengguna transfer ke rekening di `.env`, lalu mengirim nominal, nama pengirim,
  dan referensi transaksi bank dari aplikasi. Admin memeriksa mutasi bank; saldo hanya masuk setelah disetujui.
- **Uang masuk**: ke akun merchant Midtrans, lalu dicairkan (settlement) ke rekening bank yang kamu daftarkan
  di Midtrans. Jadwal pencairan dan potongan per transaksi diatur Midtrans (cek di dashboard Midtrans).

## Yang perlu disiapkan

1. **VPS** Ubuntu 22.04/24.04, minimal 2 core / RAM 2 GB, lokasi Indonesia (supaya laga realtime lancar).
2. **Domain** + 1 record DNS: `A  api  →  IP VPS` (contoh: `api.keeyx.my.id`).
3. **SMTP** untuk kode OTP login (untuk awal bisa Gmail + App Password).
4. **Google OAuth Web Client ID** (Google Cloud Console › Credentials) bila ingin login Google.
5. **Akun Midtrans** (Sandbox dulu untuk uji, lalu Production setelah lolos verifikasi).

## Pasang (sekali)

```bash
# di VPS, sebagai root / sudo
apt-get install -y unzip
unzip KeeyX.zip -d keeyx && cd keeyx/backend
sudo bash deploy/setup-vps.sh api.domainmu.com email@kamu.com
```

Skrip ini memasang Docker, Caddy (HTTPS otomatis), firewall, membuat kunci VIP dan rahasia server,
menjalankan database, migrasi tabel, lalu API. Di akhir ia menampilkan nilai untuk GitHub.

Kalau API belum menyala karena `.env` belum lengkap, buka `backend/.env`, isi:

| Kunci | Isi |
|---|---|
| `GOOGLE_WEB_CLIENT_ID` | Client ID Google (Web) |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASS`, `SMTP_FROM` | akun email pengirim OTP |
| `MIDTRANS_ENV` | `sandbox` (uji) / `production` |
| `MIDTRANS_SERVER_KEY`, `MIDTRANS_CLIENT_KEY` | dari dashboard Midtrans untuk checkout VIP langsung |
| `TOPUP_BANK_NAME` | nama bank tujuan Wallet |
| `TOPUP_BANK_ACCOUNT_NAME` | nama pemilik rekening |
| `TOPUP_BANK_ACCOUNT_NUMBER` | nomor rekening |
| `TOPUP_TRANSFER_INSTRUCTIONS` | petunjuk transfer dalam aplikasi |
| `ADMIN_EMAILS`, `ADMIN_ROLE_MAP` | email admin dan perannya (`email:owner` untuk pemilik) |

lalu: `docker compose up -d --build api`

## Hubungkan ke app

1. GitHub › Settings › Secrets and variables › Actions › **Variables**:
   - `KEEYX_API_BASE_URL` = `https://api.domainmu.com`
   - `KEEYX_VIP_PUBLIC_KEY_BASE64` = nilai yang ditampilkan skrip
   - `KEEYX_GOOGLE_WEB_CLIENT_ID` = Client ID OAuth **tipe Web** (sama dengan `GOOGLE_WEB_CLIENT_ID` di `.env`)
   - Untuk login Google, buat juga OAuth Client **tipe Android** di Google Cloud Console (package `com.keey.x`
     + SHA-1 keystore rilis: `keytool -list -v -keystore release.p12`). Tanpa itu Google menolak login.
2. Jalankan workflow **Build KeeyX 1.0.0**, pasang APK baru.
3. Midtrans dashboard › Settings › Payment notification URL:
   `https://api.domainmu.com/v1/payments/midtrans/webhook` (untuk checkout VIP langsung).
4. Tab Top-up Manual di `/admin` aktif setelah tiga variabel rekening terisi; admin pemeriksa
   wajib memiliki peran `approver` atau `owner` dan MFA aktif.

## Cek & rawat

- Sehat? buka `https://api.domainmu.com/healthz` → `{"status":"ok"}`
- Log: `docker compose logs -f api`
- Update server (setelah KeeyX.zip baru): ganti folder `src`/`migrations`, lalu
  `docker compose run --rm --no-deps -e PGSSLMODE=disable api node src/migrate.js && docker compose up -d --build api`
- Cadangan database: `docker compose exec -T db pg_dump -U keeyx keeyx | gzip > keeyx-$(date +%F).sql.gz`
- **Simpan cadangan `secrets/` dan `.env`** di tempat aman. Jangan pernah dibagikan atau di-commit.


## Promo VIP (semua paket)
Isi di `.env`: `PROMO_JSON_URL=https://raw.githubusercontent.com/<user>/<repo>/main/promo/promo.json`. Repo privat: isi juga `PROMO_JSON_TOKEN` (fine-grained token, izin Contents: read untuk repo ini saja). Untuk aplikasi Android, isi variable repo `KEEYX_PROMO_URL=https://<domain-api>/v1/promo` (endpoint publik, tidak perlu token).
(repo harus publik). Server mengecek tiap 10 menit dan memberi diskon yang sama ke semua paket, sesuai workflow
**Atur Promo VIP** (isi `lama` hari dan `diskon` persen; `lama` = 0 mematikan promo).
